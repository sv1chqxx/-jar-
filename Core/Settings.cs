using System.IO;
using System.Text.Json;

namespace UntilitsLauncher.Core;

public sealed class Settings
{
    public string Nick { get; set; } = "Player";
    public int RamGb { get; set; } = 4;
    public string Version { get; set; } = "1.21.11";
    public string GameDir { get; set; } = DefaultGameDir;
    public string ModsDir { get; set; } = "";
    public bool Fullscreen { get; set; }
    public bool CloseAfter { get; set; }
    public bool InstallUntilits { get; set; } = true;
    public string ExtraJvm { get; set; } = "";
    public Dictionary<string, bool> Modules { get; set; } = new();

    public static string DefaultGameDir =>
        Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), ".untilits");

    public string EffectiveModsDir =>
        string.IsNullOrWhiteSpace(ModsDir) ? Path.Combine(GameDir, "mods") : ModsDir;

    static string FilePath => Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "UntilitsLauncher", "launcher.json");

    public static Settings Load()
    {
        try
        {
            if (File.Exists(FilePath))
            {
                var s = JsonSerializer.Deserialize<Settings>(File.ReadAllText(FilePath));
                if (s != null)
                {
                    if (string.IsNullOrWhiteSpace(s.GameDir)) s.GameDir = DefaultGameDir;
                    s.Modules ??= new();
                    return s;
                }
            }
        }
        catch { }
        return new Settings();
    }

    public void Save()
    {
        try
        {
            Directory.CreateDirectory(Path.GetDirectoryName(FilePath)!);
            File.WriteAllText(FilePath, JsonSerializer.Serialize(this, new JsonSerializerOptions { WriteIndented = true }));
        }
        catch { }
    }

    public void SaveModulesFile()
    {
        try
        {
            var dir = Path.Combine(GameDir, "config");
            Directory.CreateDirectory(dir);
            File.WriteAllText(Path.Combine(dir, "untilits-modules.json"),
                JsonSerializer.Serialize(Modules, new JsonSerializerOptions { WriteIndented = true }));
        }
        catch { }
    }
}
