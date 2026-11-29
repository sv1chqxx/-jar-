namespace UntilitsLauncher.Core;

public sealed record ModuleDef(string Id, string Name, string Icon, string Category, bool DefaultOn);

public static class ModuleCatalog
{
    public static readonly ModuleDef[] All =
    {
        new("MediaPlayer",   "Media Player",     "♫",  "HUD", false),
        new("Scoreboard",    "Scoreboard",       "▤",  "HUD", true),
        new("BossBar",       "Boss Bar",         "▬",  "HUD", true),
        new("FPS",           "FPS",              "⏱",  "HUD", true),
        new("Coordinates",   "Coordinates",      "⌖",  "HUD", false),
        new("CPS",           "CPS",              "🖱",  "HUD", false),
        new("ReachDisplay",  "Reach Display",    "↔",  "HUD", false),
        new("Ping",          "Ping",             "📶", "HUD", false),
        new("Clock",         "Clock",            "🕒", "HUD", false),
        new("PotionEffects", "Potion Effects",   "⚗",  "HUD", true),
        new("ArmorStatus",   "Armor Status",     "🛡", "HUD", true),
        new("Keystrokes",    "Keystrokes",       "⌨",  "HUD", true),
        new("HungerBar",     "Hunger Bar",       "🍗", "HUD", true),
        new("Crosshair",     "Crosshair",        "⊕",  "HUD", true),
        new("ShulkerPreview","Shulker Preview",  "▦",  "HUD", true),
        new("Waypoints",     "Waypoints",        "⚑",  "HUD", true),
        new("TextHotkeys",   "Text Hotkeys",     "✎",  "HUD", true),
        new("ToggleSneakSprint","Toggle Sneak/Sprint","🏃","Управление", false),
        new("Freelook",      "Freelook",         "↻",  "Управление", true),
        new("Zoom",          "Zoom",             "🔍", "Управление", true),
        new("GuiScale",      "GUI Scale",        "▣",  "Управление", true),
        new("IdentityChanger","Identity Changer","☺",  "Управление", false),
        new("NoRender",      "No Render",        "🚫", "Графика", false),
        new("Lighting",      "Lighting",         "☀",  "Графика", true),
        new("ColorSaturation","Color Saturation","◐",  "Графика", false),
        new("MotionBlur",    "Motion Blur",      "≋",  "Графика", false),
        new("ScreenStretch", "Screen Stretch",   "⤢",  "Графика", false),
        new("HurtCam",       "Hurt Cam",         "📷", "Графика", true),
        new("CustomSky",     "Custom Sky",       "☁",  "Графика", false),
        new("WeatherChanger","Weather Changer",  "🌧", "Графика", false),
        new("TimeChanger",   "Time Changer",     "🌓", "Графика", true),
        new("FogCustomizer", "Fog Customizer",   "🌫", "Графика", false),
        new("CustomGlint",   "Custom Glint",     "✦",  "Графика", false),
        new("KillEffect",    "Kill Effect",      "👻", "Бой/предметы", true),
        new("HitColor",      "Hit Color",        "💧", "Бой/предметы", true),
        new("Hitbox",        "Hitbox",           "🧊", "Бой/предметы", false),
        new("BlockOutline",  "Block Outline",    "⬡",  "Бой/предметы", false),
        new("ViewModel",     "View Model",       "🗡", "Бой/предметы", false),
        new("SwingAnimation","Swing Animation",  "⚔",  "Бой/предметы", false),
        new("Items2D",       "2D Items",         "◫",  "Бой/предметы", true),
        new("ItemPhysics",   "Item Physics",     "⤓",  "Бой/предметы", false),
        new("ItemResize",    "Item Resize",      "⬚",  "Бой/предметы", true),
    };
}
