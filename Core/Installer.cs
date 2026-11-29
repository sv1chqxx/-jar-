using System.Diagnostics;
using System.IO;
using System.IO.Compression;
using System.Net.Http;
using System.Reflection;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;

namespace UntilitsLauncher.Core;

public sealed record ModHit(string Id, string Title, string Description, long Downloads);

public sealed class Installer
{
    public const string UntilitsModVersion = "1.21.11";

    readonly Settings s;
    readonly Action<string> log;
    readonly Action<double, string> progress;
    static readonly HttpClient Http = MakeHttp();

    public Installer(Settings settings, Action<string> log, Action<double, string> progress)
    {
        s = settings; this.log = log; this.progress = progress;
    }

    static HttpClient MakeHttp()
    {
        var c = new HttpClient { Timeout = TimeSpan.FromMinutes(10) };
        c.DefaultRequestHeaders.UserAgent.ParseAdd("UntilitsLauncher/2.0");
        return c;
    }

    static async Task<JsonNode> GetJson(string url, CancellationToken ct)
        => JsonNode.Parse(await Http.GetStringAsync(url, ct))!;

    static string Sha1File(string path)
    {
        using var f = File.OpenRead(path);
        return Convert.ToHexString(SHA1.HashData(f)).ToLowerInvariant();
    }

    static async Task Download(string url, string path, string sha1, CancellationToken ct)
    {
        Directory.CreateDirectory(Path.GetDirectoryName(path)!);
        var part = path + ".part";
        for (int attempt = 1; ; attempt++)
        {
            try
            {
                using var resp = await Http.GetAsync(url, HttpCompletionOption.ResponseHeadersRead, ct);
                resp.EnsureSuccessStatusCode();
                await using (var fs = File.Create(part))
                    await resp.Content.CopyToAsync(fs, ct);
                if (sha1 != null && !Sha1File(part).Equals(sha1, StringComparison.OrdinalIgnoreCase))
                    throw new Exception("Контрольная сумма не совпала: " + Path.GetFileName(path));
                File.Move(part, path, true);
                return;
            }
            catch (Exception) when (attempt < 3 && !ct.IsCancellationRequested)
            {
                await Task.Delay(700 * attempt, ct);
            }
        }
    }

    static bool RuleAllows(JsonNode rules)
    {
        if (rules == null) return true;
        bool allowed = false;
        foreach (var r in rules.AsArray())
        {
            bool match = true;
            if (r["features"] != null) match = false;
            var os = r["os"];
            if (match && os != null)
            {
                var name = (string)os["name"];
                var arch = (string)os["arch"];
                if (name != null && name != "windows") match = false;
                if (arch != null && arch == "x86") match = false;
            }
            if (match) allowed = (string)r["action"] == "allow";
        }
        return allowed;
    }

    static string MavenPath(string name)
    {
        var p = name.Split(':');
        var group = p[0].Replace('.', '/');
        var file = p[1] + "-" + p[2] + (p.Length > 3 ? "-" + p[3] : "") + ".jar";
        return $"{group}/{p[1]}/{p[2]}/{file}";
    }

    static string OfflineUuid(string nick)
    {
        var h = MD5.HashData(Encoding.UTF8.GetBytes("OfflinePlayer:" + nick));
        h[6] = (byte)((h[6] & 0x0f) | 0x30);
        h[8] = (byte)((h[8] & 0x3f) | 0x80);
        var x = Convert.ToHexString(h).ToLowerInvariant();
        return $"{x[..8]}-{x[8..12]}-{x[12..16]}-{x[16..20]}-{x[20..]}";
    }

    static string Sub(string arg, Dictionary<string, string> vars)
        => Regex.Replace(arg, @"\$\{(\w+)\}", m => vars.TryGetValue(m.Groups[1].Value, out var v) ? v : m.Value);

    static void CollectArgs(JsonNode list, Dictionary<string, string> vars, List<string> outList)
    {
        if (list == null) return;
        foreach (var a in list.AsArray())
        {
            if (a is JsonValue)
            {
                outList.Add(Sub((string)a, vars));
                continue;
            }
            if (!RuleAllows(a["rules"])) continue;
            var v = a["value"];
            if (v is JsonArray arr) foreach (var x in arr) outList.Add(Sub((string)x, vars));
            else if (v != null) outList.Add(Sub((string)v, vars));
        }
    }

    public static async Task<List<string>> GetFabricGameVersions(CancellationToken ct)
    {
        var j = await GetJson("https://meta.fabricmc.net/v2/versions/game", ct);
        return j.AsArray().Where(x => (bool?)x["stable"] == true).Select(x => (string)x["version"]).ToList();
    }

    async Task<string> EnsureJava(CancellationToken ct)
    {
        var root = Path.Combine(s.GameDir, "runtime", "jre21");
        var exe = Path.Combine(root, "bin", "java.exe");
        if (File.Exists(exe)) return exe;

        log("Java 21 не найдена, скачиваем Temurin JRE 21…");
        var rt = Path.Combine(s.GameDir, "runtime");
        Directory.CreateDirectory(rt);
        var zip = Path.Combine(rt, "jre21.zip");
        var tmp = Path.Combine(rt, "tmp");
        await Download("https://api.adoptium.net/v3/binary/latest/21/ga/windows/x64/jre/hotspot/normal/eclipse", zip, null, ct);
        if (Directory.Exists(tmp)) Directory.Delete(tmp, true);
        ZipFile.ExtractToDirectory(zip, tmp);
        var inner = Directory.GetDirectories(tmp).FirstOrDefault() ?? throw new Exception("Не удалось установить Java 21");
        if (Directory.Exists(root)) Directory.Delete(root, true);
        Directory.Move(inner, root);
        Directory.Delete(tmp, true);
        File.Delete(zip);
        if (!File.Exists(exe)) throw new Exception("Не удалось установить Java 21");
        return exe;
    }

    async Task EnsureFabricApi(string mc, string modsDir, CancellationToken ct)
    {
        var have = Directory.GetFiles(modsDir, "fabric-api*.jar");
        if (have.Length > 0) { log("Fabric API уже есть: " + Path.GetFileName(have[0])); return; }
        log("Скачиваем Fabric API…");
        await InstallFromProject("fabric-api", mc, modsDir, new HashSet<string>(), ct);
    }

    void InstallUntilitsJar(string mc, string modsDir)
    {
        if (!s.InstallUntilits) return;
        if (mc != UntilitsModVersion)
        {
            log($"Мод Untilits собран под {UntilitsModVersion} и для {mc} не ставится");
            return;
        }
        using var res = Assembly.GetExecutingAssembly().GetManifestResourceStream("untilits.jar")
                        ?? throw new Exception("Мод Untilits не найден внутри лаунчера");
        var dst = Path.Combine(modsDir, "untilits.jar");
        if (File.Exists(dst) && new FileInfo(dst).Length == res.Length) { log("Мод Untilits актуален"); return; }
        using var fs = File.Create(dst);
        res.CopyTo(fs);
        log("Мод Untilits установлен");
    }

    async Task InstallFromProject(string projectId, string mc, string modsDir, HashSet<string> seen, CancellationToken ct)
    {
        if (!seen.Add(projectId)) return;
        var url = $"https://api.modrinth.com/v2/project/{projectId}/version" +
                  $"?game_versions={Uri.EscapeDataString("[\"" + mc + "\"]")}&loaders={Uri.EscapeDataString("[\"fabric\"]")}";
        var versions = (await GetJson(url, ct)).AsArray();
        if (versions.Count == 0) throw new Exception("Нет версии мода для " + mc);
        var ver = versions[0]!;
        var files = ver["files"]!.AsArray();
        var file = files.FirstOrDefault(f => (bool?)f["primary"] == true) ?? files[0]!;
        var name = (string)file["filename"];
        log("Скачиваем " + name);
        await Download((string)file["url"], Path.Combine(modsDir, name), (string)file["hashes"]?["sha1"], ct);

        var deps = ver["dependencies"]?.AsArray();
        if (deps == null) return;
        foreach (var d in deps)
        {
            var pid = (string)d["project_id"];
            if (pid == null || (string)d["dependency_type"] != "required") continue;
            if (pid == "P7dR8mSH") continue;
            try { await InstallFromProject(pid, mc, modsDir, seen, ct); }
            catch (Exception e) { log("Зависимость не установлена: " + e.Message); }
        }
    }

    public async Task<List<ModHit>> SearchMods(string query, string mc, CancellationToken ct)
    {
        var facets = $"[[\"project_type:mod\"],[\"categories:fabric\"],[\"versions:{mc}\"]]";
        var url = $"https://api.modrinth.com/v2/search?query={Uri.EscapeDataString(query ?? "")}" +
                  $"&facets={Uri.EscapeDataString(facets)}&limit=25&index=downloads";
        var j = await GetJson(url, ct);
        var list = new List<ModHit>();
        foreach (var h in j["hits"]!.AsArray())
            list.Add(new ModHit((string)h["project_id"], (string)h["title"], (string)h["description"], (long)h["downloads"]));
        return list;
    }

    public async Task InstallMod(string projectId, CancellationToken ct)
    {
        var dir = s.EffectiveModsDir;
        Directory.CreateDirectory(dir);
        await InstallFromProject(projectId, s.Version, dir, new HashSet<string>(), ct);
    }

    public async Task<Process> PrepareAndLaunch(CancellationToken ct)
    {
        var mc = s.Version;
        var gd = s.GameDir;
        Directory.CreateDirectory(gd);
        var versionsDir = Path.Combine(gd, "versions");
        var libs = Path.Combine(gd, "libraries");
        var assets = Path.Combine(gd, "assets");

        progress(0.02, "Java");
        var java = await EnsureJava(ct);

        progress(0.08, "Версии");
        log("Получаем список версий…");
        var vdir = Path.Combine(versionsDir, mc);
        var vjson = Path.Combine(vdir, mc + ".json");
        if (!File.Exists(vjson))
        {
            var manifest = await GetJson("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json", ct);
            var entry = manifest["versions"]!.AsArray().FirstOrDefault(v => (string)v["id"] == mc)
                        ?? throw new Exception("Версия не найдена: " + mc);
            await Download((string)entry["url"], vjson, (string)entry["sha1"], ct);
        }
        var van = JsonNode.Parse(File.ReadAllText(vjson))!;

        log("Получаем Fabric…");
        string fabId = null;
        try
        {
            var loaders = (await GetJson("https://meta.fabricmc.net/v2/versions/loader/" + mc, ct)).AsArray();
            if (loaders.Count == 0) throw new Exception("Fabric недоступен для " + mc);
            var pick = loaders.FirstOrDefault(x => (bool?)x["loader"]?["stable"] == true) ?? loaders[0]!;
            var lv = (string)pick["loader"]["version"];
            fabId = $"fabric-loader-{lv}-{mc}";
            var fp = Path.Combine(versionsDir, fabId, fabId + ".json");
            if (!File.Exists(fp))
            {
                Directory.CreateDirectory(Path.GetDirectoryName(fp)!);
                var txt = await Http.GetStringAsync($"https://meta.fabricmc.net/v2/versions/loader/{mc}/{lv}/profile/json", ct);
                File.WriteAllText(fp, txt);
            }
        }
        catch (HttpRequestException)
        {
            if (Directory.Exists(versionsDir))
            {
                var local = Directory.GetDirectories(versionsDir, "fabric-loader-*-" + mc).FirstOrDefault();
                if (local != null) fabId = Path.GetFileName(local);
            }
            if (fabId == null) throw;
            log("Нет сети, используем установленный " + fabId);
        }
        var fab = JsonNode.Parse(File.ReadAllText(Path.Combine(versionsDir, fabId, fabId + ".json")))!;

        progress(0.15, "Клиент");
        log("Клиент Minecraft…");
        var cl = van["downloads"]!["client"]!;
        var clientJar = Path.Combine(vdir, mc + ".jar");
        if (!File.Exists(clientJar) || new FileInfo(clientJar).Length != (long)cl["size"])
            await Download((string)cl["url"], clientJar, (string)cl["sha1"], ct);

        progress(0.25, "Библиотеки");
        var cp = new List<string>();
        var seen = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        foreach (var lib in van["libraries"]!.AsArray())
        {
            if (lib!["rules"] != null && !RuleAllows(lib["rules"])) continue;
            var art = lib["downloads"]?["artifact"];
            if (art == null) continue;
            var path = Path.Combine(libs, ((string)art["path"]).Replace('/', Path.DirectorySeparatorChar));
            if (!File.Exists(path)) { log("Библиотека " + Path.GetFileName(path)); await Download((string)art["url"], path, (string)art["sha1"], ct); }
            if (seen.Add(path)) cp.Add(path);
        }
        foreach (var lib in fab["libraries"]!.AsArray())
        {
            var rel = MavenPath((string)lib!["name"]);
            var baseUrl = (string)lib["url"] ?? "https://maven.fabricmc.net/";
            if (!baseUrl.EndsWith('/')) baseUrl += "/";
            var path = Path.Combine(libs, rel.Replace('/', Path.DirectorySeparatorChar));
            if (!File.Exists(path)) { log("Библиотека " + Path.GetFileName(path)); await Download(baseUrl + rel, path, null, ct); }
            if (seen.Add(path)) cp.Add(path);
        }
        cp.Add(clientJar);

        progress(0.35, "Ресурсы");
        log("Ресурсы игры…");
        var ai = van["assetIndex"]!;
        var aid = (string)ai["id"];
        var idxPath = Path.Combine(assets, "indexes", aid + ".json");
        if (!File.Exists(idxPath)) await Download((string)ai["url"], idxPath, (string)ai["sha1"], ct);
        var objs = JsonNode.Parse(File.ReadAllText(idxPath))!["objects"]!.AsObject();
        var todo = new List<string>();
        foreach (var kv in objs)
        {
            var hash = (string)kv.Value!["hash"];
            if (!File.Exists(Path.Combine(assets, "objects", hash[..2], hash))) todo.Add(hash);
        }
        if (todo.Count > 0)
        {
            log($"Нужно скачать ресурсов: {todo.Count}");
            using var sem = new SemaphoreSlim(16);
            int done = 0;
            await Task.WhenAll(todo.Select(async h =>
            {
                await sem.WaitAsync(ct);
                try
                {
                    await Download("https://resources.download.minecraft.net/" + h[..2] + "/" + h,
                        Path.Combine(assets, "objects", h[..2], h), h, ct);
                }
                finally
                {
                    sem.Release();
                    var n = Interlocked.Increment(ref done);
                    if (n % 25 == 0 || n == todo.Count)
                        progress(0.35 + 0.5 * n / todo.Count, $"Ресурсы {n}/{todo.Count}");
                }
            }));
        }

        progress(0.88, "Моды");
        log("Моды…");
        var modsDir = s.EffectiveModsDir;
        Directory.CreateDirectory(modsDir);
        await EnsureFabricApi(mc, modsDir, ct);
        InstallUntilitsJar(mc, modsDir);
        s.SaveModulesFile();

        progress(0.95, "Запуск");
        log("Запуск…");
        var natives = Path.Combine(vdir, "natives");
        Directory.CreateDirectory(natives);
        var nick = s.Nick;
        var vars = new Dictionary<string, string>
        {
            ["auth_player_name"] = nick,
            ["version_name"] = fabId,
            ["game_directory"] = gd,
            ["assets_root"] = assets,
            ["assets_index_name"] = aid,
            ["auth_uuid"] = OfflineUuid(nick),
            ["auth_access_token"] = "0",
            ["clientid"] = "0",
            ["auth_xuid"] = "0",
            ["user_type"] = "legacy",
            ["version_type"] = "release",
            ["classpath"] = string.Join(";", cp),
            ["natives_directory"] = natives,
            ["launcher_name"] = "UntilitsLauncher",
            ["launcher_version"] = "2.0",
            ["classpath_separator"] = ";",
            ["library_directory"] = libs,
        };

        var psi = new ProcessStartInfo(java)
        {
            WorkingDirectory = gd,
            UseShellExecute = false,
            CreateNoWindow = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
        };
        var a = psi.ArgumentList;
        a.Add("-Xmx" + s.RamGb + "G");
        a.Add("-Xms" + Math.Min(s.RamGb, 2) + "G");
        foreach (var f in new[]
        {
            "-XX:+UseG1GC", "-XX:+ParallelRefProcEnabled", "-XX:MaxGCPauseMillis=200",
            "-XX:+UnlockExperimentalVMOptions", "-XX:+DisableExplicitGC", "-XX:G1NewSizePercent=30",
            "-XX:G1MaxNewSizePercent=40", "-XX:G1HeapRegionSize=8M", "-XX:G1ReservePercent=20",
            "-XX:G1HeapWastePercent=5", "-XX:G1MixedGCCountTarget=4", "-XX:InitiatingHeapOccupancyPercent=15",
            "-XX:G1MixedGCLiveThresholdPercent=90", "-XX:G1RSetUpdatingPauseTimePercent=5",
            "-XX:SurvivorRatio=32", "-XX:+PerfDisableSharedMem", "-XX:MaxTenuringThreshold=1",
        }) a.Add(f);
        if (!string.IsNullOrWhiteSpace(s.ExtraJvm))
            foreach (var x in s.ExtraJvm.Split(' ', StringSplitOptions.RemoveEmptyEntries)) a.Add(x);
        if (!string.Equals(Path.GetFullPath(modsDir), Path.GetFullPath(Path.Combine(gd, "mods")), StringComparison.OrdinalIgnoreCase))
            a.Add("-Dfabric.addMods=" + modsDir);

        var jvm = new List<string>();
        CollectArgs(van["arguments"]?["jvm"], vars, jvm);
        CollectArgs(fab["arguments"]?["jvm"], vars, jvm);
        foreach (var x in jvm) a.Add(x);
        a.Add((string)fab["mainClass"]);
        var game = new List<string>();
        CollectArgs(van["arguments"]?["game"], vars, game);
        CollectArgs(fab["arguments"]?["game"], vars, game);
        foreach (var x in game) a.Add(x);
        if (s.Fullscreen) a.Add("--fullscreen");

        var p = Process.Start(psi) ?? throw new Exception("Не удалось запустить Java");
        progress(1, "Игра запущена");
        log("Игра запущена, PID " + p.Id);
        return p;
    }
}
