# Untilits Launcher

WPF, .NET 8. The GitHub Actions workflow (`.github/workflows/build.yml`) builds the exe on `windows-latest` and publishes a Release.

Build locally (Windows + .NET 8 SDK):

    dotnet publish -c Release -r win-x64 --self-contained false -p:PublishSingleFile=true

Output: `bin\Release\net8.0-windows\win-x64\publish\UntilitsLauncher.exe`

The `Resources/untilits.jar` mod is fetched at build time by the workflow (not committed).
