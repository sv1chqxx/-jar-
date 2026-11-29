using System.ComponentModel;
using System.Windows.Media;

namespace UntilitsLauncher.Core;

public sealed class ModuleVm : INotifyPropertyChanged
{
    static readonly Brush On = Make("#2ECC71");
    static readonly Brush Off = Make("#E5484D");
    static Brush Make(string hex)
    {
        var b = (Brush)new BrushConverter().ConvertFromString(hex)!;
        b.Freeze();
        return b;
    }

    bool isOn;
    public ModuleDef Def { get; }
    public ModuleVm(ModuleDef def, bool on) { Def = def; isOn = on; }

    public string Id => Def.Id;
    public string Name => Def.Name;
    public string Icon => Def.Icon;
    public string Category => Def.Category;

    public bool IsOn
    {
        get => isOn;
        set
        {
            if (isOn == value) return;
            isOn = value;
            PropertyChanged?.Invoke(this, new PropertyChangedEventArgs(nameof(IsOn)));
            PropertyChanged?.Invoke(this, new PropertyChangedEventArgs(nameof(StatusText)));
            PropertyChanged?.Invoke(this, new PropertyChangedEventArgs(nameof(StatusBrush)));
        }
    }

    public string StatusText => isOn ? "ВКЛЮЧЕНО" : "ВЫКЛЮЧЕНО";
    public Brush StatusBrush => isOn ? On : Off;

    public event PropertyChangedEventHandler PropertyChanged;
}

public sealed record InstalledMod(string Name, string SizeText, string Path);
