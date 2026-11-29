using System.Collections.ObjectModel;
using System.ComponentModel;
using System.Diagnostics;
using System.IO;
using System.Text.RegularExpressions;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Data;
using System.Windows.Input;
using UntilitsLauncher.Core;

namespace UntilitsLauncher;

public partial class MainWindow : Window
{
    static readonly string[] Versions = { "1.21.11", "1.21.10", "1.21.8", "1.21.4", "1.20.1" };

    readonly Settings S = Settings.Load();
    readonly ObservableCollection<ModuleVm> modules = new();
    readonly ObservableCollection<ModHit> hits = new();
    readonly ObservableCollection<InstalledMod> installed = new();
    readonly ICollectionView moduleView;
    string category = "Все";
    Process game;
    bool ready;

    public MainWindow()
    {
        InitializeComponent();

        foreach (var d in ModuleCatalog.All)
            modules.Add(new ModuleVm(d, S.Modules.TryGetValue(d.Id, out var v) ? v : d.DefaultOn));
        moduleView = CollectionViewSource.GetDefaultView(modules);
        moduleView.Filter = FilterModule;
        ModuleList.ItemsSource = moduleView;
        ModResults.ItemsSource = hits;
        InstalledList.ItemsSource = installed;

        if (!Versions.Contains(S.Version)) S.Version = Versions[0];
        foreach (var ver in Versions)
        {
            var rb = new RadioButton
            {
                Content = ver,
                Tag = ver,
                GroupName = "ver",
                Style = (Style)FindResource("Chip"),
                IsChecked = ver == S.Version
            };
            rb.Checked += Version_Checked;
            VersionPanel.Children.Add(rb);
        }

        NickBox.Text = S.Nick;
        RamSlider.Value = Math.Clamp(S.RamGb, 1, 16);
        ExtraJvmBox.Text = S.ExtraJvm;
        GameDirBox.Text = S.GameDir;
        ModsDirBox.Text = S.ModsDir;
        FullscreenChk.IsChecked = S.Fullscreen;
        CloseAfterChk.IsChecked = S.CloseAfter;
        UntilitsChk.IsChecked = S.InstallUntilits;

        ready = true;
        RefreshAll();
    }

    void TitleBar_Down(object sender, MouseButtonEventArgs e)
    {
        if (e.ButtonState == MouseButtonState.Pressed) DragMove();
    }
    void Min_Click(object sender, RoutedEventArgs e) => WindowState = WindowState.Minimized;
    void Close_Click(object sender, RoutedEventArgs e) => Close();

    void Nav_Checked(object sender, RoutedEventArgs e)
    {
        if (!ready) return;
        var tag = (string)((RadioButton)sender).Tag;
        PagePlay.Visibility = tag == "Play" ? Visibility.Visible : Visibility.Collapsed;
        PageModules.Visibility = tag == "Modules" ? Visibility.Visible : Visibility.Collapsed;
        PageMods.Visibility = tag == "Mods" ? Visibility.Visible : Visibility.Collapsed;
        PageSettings.Visibility = tag == "Settings" ? Visibility.Visible : Visibility.Collapsed;
        if (tag == "Mods") RefreshInstalled();
    }

    void RefreshAll()
    {
        SideNick.Text = S.Nick;
        SideVer.Text = "Fabric " + S.Version;
        PathsInfo.Text = $"Папка игры: {S.GameDir}\nПапка модов: {S.EffectiveModsDir}";
        EffInfo.Text = "Сейчас используется: " + S.EffectiveModsDir;
        RamLabel.Text = $"ПАМЯТЬ: {S.RamGb} ГБ";
        UpdateModuleCount();
        RefreshInstalled();
    }

    void AddLog(string line)
    {
        Dispatcher.Invoke(() =>
        {
            LogBox.AppendText(line + "\n");
            LogBox.ScrollToEnd();
            StatusText.Text = line.Length > 90 ? line[..90] + "…" : line;
        });
    }

    void SetProgress(double v, string text)
    {
        Dispatcher.Invoke(() =>
        {
            Prog.Value = v;
            StatusText.Text = text;
        });
    }

    void Version_Checked(object sender, RoutedEventArgs e)
    {
        if (!ready) return;
        S.Version = (string)((RadioButton)sender).Tag;
        S.Save();
        RefreshAll();
    }

    async void Play_Click(object sender, RoutedEventArgs e)
    {
        if (game is { HasExited: false }) return;
        ApplySettingsFromUi();
        if (!Regex.IsMatch(S.Nick, "^[A-Za-z0-9_]{3,16}$"))
        {
            StatusText.Text = "Ник: от 3 до 16 символов, буквы, цифры и _";
            return;
        }
        S.Save();
        PlayBtn.IsEnabled = false;
        Prog.Value = 0;
        LogBox.Clear();
        try
        {
            var inst = new Installer(S, AddLog, SetProgress);
            var p = await Task.Run(() => inst.PrepareAndLaunch(CancellationToken.None));
            game = p;
            p.OutputDataReceived += (_, a) => { if (a.Data != null) AddLog(a.Data); };
            p.ErrorDataReceived += (_, a) => { if (a.Data != null) AddLog(a.Data); };
            p.EnableRaisingEvents = true;
            p.Exited += (_, _) => Dispatcher.Invoke(() =>
            {
                AddLog($"Игра закрыта (код {p.ExitCode})");
                PlayBtn.Content = "ИГРАТЬ";
                PlayBtn.IsEnabled = true;
                Prog.Value = 0;
            });
            p.BeginOutputReadLine();
            p.BeginErrorReadLine();
            PlayBtn.Content = "ИГРА ЗАПУЩЕНА";
            if (S.CloseAfter) Close();
        }
        catch (Exception ex)
        {
            AddLog("ОШИБКА: " + ex.Message);
            StatusText.Text = "Ошибка, см. журнал";
            PlayBtn.IsEnabled = true;
        }
    }

    bool FilterModule(object o)
    {
        var m = (ModuleVm)o;
        if (category != "Все" && m.Category != category) return false;
        var q = ModuleSearch?.Text?.Trim();
        return string.IsNullOrEmpty(q) || m.Name.Contains(q, StringComparison.OrdinalIgnoreCase);
    }

    void ModuleSearch_Changed(object sender, TextChangedEventArgs e)
    {
        if (!ready) return;
        moduleView.Refresh();
    }

    void Cat_Checked(object sender, RoutedEventArgs e)
    {
        if (!ready) return;
        category = (string)((RadioButton)sender).Tag;
        moduleView.Refresh();
    }

    void SaveModules()
    {
        foreach (var m in modules) S.Modules[m.Id] = m.IsOn;
        S.Save();
        S.SaveModulesFile();
        UpdateModuleCount();
    }

    void UpdateModuleCount()
    {
        ModuleCount.Text = $"Включено {modules.Count(m => m.IsOn)} из {modules.Count}";
    }

    void Module_Click(object sender, RoutedEventArgs e)
    {
        var vm = (ModuleVm)((FrameworkElement)sender).DataContext;
        vm.IsOn = !vm.IsOn;
        SaveModules();
    }

    void AllOn_Click(object sender, RoutedEventArgs e)
    {
        foreach (var m in modules) m.IsOn = true;
        SaveModules();
    }

    void AllOff_Click(object sender, RoutedEventArgs e)
    {
        foreach (var m in modules) m.IsOn = false;
        SaveModules();
    }

    void ModDefaults_Click(object sender, RoutedEventArgs e)
    {
        foreach (var m in modules) m.IsOn = m.Def.DefaultOn;
        SaveModules();
    }

    void ModQuery_KeyDown(object sender, KeyEventArgs e)
    {
        if (e.Key == Key.Enter) ModSearch_Click(sender, e);
    }

    async void ModSearch_Click(object sender, RoutedEventArgs e)
    {
        ModStatus.Text = "Загрузка…";
        try
        {
            var inst = new Installer(S, AddLog, (_, _) => { });
            var r = await inst.SearchMods(ModQuery.Text, S.Version, CancellationToken.None);
            hits.Clear();
            foreach (var h in r) hits.Add(h);
            ModStatus.Text = r.Count == 0
                ? "Ничего не найдено"
                : $"Modrinth · Minecraft {S.Version} · Fabric";
        }
        catch (Exception ex)
        {
            ModStatus.Text = "Ошибка: " + ex.Message;
        }
    }

    async void ModInstall_Click(object sender, RoutedEventArgs e)
    {
        var btn = (Button)sender;
        var hit = (ModHit)btn.DataContext;
        btn.IsEnabled = false;
        btn.Content = "Загрузка…";
        try
        {
            var inst = new Installer(S, AddLog, (_, _) => { });
            await inst.InstallMod(hit.Id, CancellationToken.None);
            btn.Content = "Установлено ✓";
            ModStatus.Text = $"Мод {hit.Title} установлен";
            RefreshInstalled();
        }
        catch (Exception ex)
        {
            btn.Content = "Установить";
            btn.IsEnabled = true;
            ModStatus.Text = "Ошибка установки: " + ex.Message;
        }
    }

    void RefreshInstalled()
    {
        installed.Clear();
        var dir = S.EffectiveModsDir;
        if (Directory.Exists(dir))
        {
            foreach (var f in Directory.GetFiles(dir, "*.jar").OrderBy(x => x, StringComparer.OrdinalIgnoreCase))
                installed.Add(new InstalledMod(Path.GetFileName(f), $"{new FileInfo(f).Length / 1024} КБ", f));
        }
        InstalledTitle.Text = $"Установленные ({installed.Count})";
    }

    void ModDelete_Click(object sender, RoutedEventArgs e)
    {
        var m = (InstalledMod)((FrameworkElement)sender).DataContext;
        try { File.Delete(m.Path); }
        catch (Exception ex) { ModStatus.Text = "Не удалось удалить: " + ex.Message; }
        RefreshInstalled();
    }

    void ApplySettingsFromUi()
    {
        S.Nick = NickBox.Text.Trim();
        S.RamGb = (int)RamSlider.Value;
        S.ExtraJvm = ExtraJvmBox.Text.Trim();
        var gd = GameDirBox.Text.Trim();
        S.GameDir = string.IsNullOrEmpty(gd) ? Settings.DefaultGameDir : gd;
        S.ModsDir = ModsDirBox.Text.Trim();
        S.Fullscreen = FullscreenChk.IsChecked == true;
        S.CloseAfter = CloseAfterChk.IsChecked == true;
        S.InstallUntilits = UntilitsChk.IsChecked == true;
    }

    void Setting_Changed(object sender, RoutedEventArgs e)
    {
        if (!ready) return;
        ApplySettingsFromUi();
        S.Save();
        RefreshAll();
    }

    void Paths_LostFocus(object sender, RoutedEventArgs e) => Setting_Changed(sender, e);

    void Ram_Changed(object sender, RoutedPropertyChangedEventArgs<double> e)
    {
        if (!ready) return;
        S.RamGb = (int)RamSlider.Value;
        RamLabel.Text = $"ПАМЯТЬ: {S.RamGb} ГБ";
        S.Save();
    }

    static string PickFolder(Window owner, string title, string initial)
    {
        var dlg = new Microsoft.Win32.OpenFolderDialog { Title = title };
        if (!string.IsNullOrWhiteSpace(initial) && Directory.Exists(initial)) dlg.InitialDirectory = initial;
        return dlg.ShowDialog(owner) == true ? dlg.FolderName : null;
    }

    void PickGameDir_Click(object sender, RoutedEventArgs e)
    {
        var p = PickFolder(this, "Папка Minecraft (куда скачивать игру)", S.GameDir);
        if (p == null) return;
        GameDirBox.Text = p;
        Setting_Changed(sender, e);
    }

    void PickModsDir_Click(object sender, RoutedEventArgs e)
    {
        var p = PickFolder(this, "Папка модов", S.EffectiveModsDir);
        if (p == null) return;
        ModsDirBox.Text = p;
        Setting_Changed(sender, e);
    }

    void ResetModsDir_Click(object sender, RoutedEventArgs e)
    {
        ModsDirBox.Text = "";
        Setting_Changed(sender, e);
    }

    void OpenFolder_Click(object sender, RoutedEventArgs e)
    {
        var tag = (string)((FrameworkElement)sender).Tag;
        var dir = tag == "mods" ? S.EffectiveModsDir : S.GameDir;
        try
        {
            Directory.CreateDirectory(dir);
            Process.Start(new ProcessStartInfo("explorer.exe", "\"" + dir + "\"") { UseShellExecute = true });
        }
        catch (Exception ex) { StatusText.Text = "Не удалось открыть: " + ex.Message; }
    }

    protected override void OnClosing(CancelEventArgs e)
    {
        try { ApplySettingsFromUi(); S.Save(); } catch { }
        base.OnClosing(e);
    }
}
