# Hapanta for IntelliJ IDEA

Create a project, explore the standard library and step through a native program without leaving IDEA. The official plugin for [Hapanta 1](https://github.com/KirilsTurkins/hapanta/releases/tag/hapanta-1) uses the installed compiler for diagnostics, inferred forms, array shapes and project-wide refactoring.

![Hapanta source in IDEA with inferred forms, a vector shape, and gutter actions for Main and tests](docs/images/editor.png)

## Install

1. Install [Hapanta 1](https://github.com/KirilsTurkins/hapanta/releases/tag/hapanta-1) with the four default tools selected.
2. Download the [plugin for IntelliJ IDEA 2026.2](https://github.com/KirilsTurkins/hapanta-intellij/releases/download/v1.0.0/hapanta-intellij-1.0.0-idea-2026.2.zip) or [the one for 2026.3](https://github.com/KirilsTurkins/hapanta-intellij/releases/download/v1.0.0/hapanta-intellij-1.0.0-idea-2026.3.zip). Check **Help → About** for your IDEA version.
3. In **Settings → Plugins**, open the gear menu, choose **Install Plugin from Disk…** and select the downloaded ZIP. Leave it intact. Restart if prompted.
4. In **Settings → Languages & Frameworks → Hapanta**, click **Check Installation**. Set the compiler path there if auto-detection picks the wrong installation.

## Try it

Open [`examples/readings.hap`](examples/readings.hap) in a trusted project. Click the gutter icon beside `Main` to run it. The program prints `⟨samples: 3, total: 32⟩`. Run the tests from the gutter to see both assertions. To create your own workspace, choose **File → New → Project → Hapanta**.

| While you work | Try this |
| --- | --- |
| Write code | Press backtick twice to search 105 glyphs by name, example or Unicode value. Type `hmain` and expand the live template. |
| Understand a program | Hover a name or glyph, follow calls or inspect inferred forms and dimensions. Use **Find Project Usages** to include unopened files. |
| Change code | Apply a lint fix or rename a binding. Review a diff for each file before renaming a shared equation. |
| Find an API | Choose **Show in Standard Library** on `std.ui.Run`. Read the signature, open its source or trace native calls. |
| Build a workspace | Select the **Hapanta** tool window. Inspect packages and resources, preview task plans, run tests or restore locked dependencies. |
| Develop a service | Start with the generated offline API tests. Review the local schema plan and development rights before starting a backend. |
| Debug and distribute | Use line or function breakpoints and inspect paused values. Build libraries, pack applications and open `.hlib` or `.hir` files to review their contents. |

[Editor and tools guide](docs/guide.md) · [Contributing and architecture](CONTRIBUTING.md) · [Language documentation](https://github.com/KirilsTurkins/hapanta/blob/hapanta-1/docs/README.md)

## Build from source

Use JDK 25 and the checked-in Gradle wrapper. Set `IDEA_HOME` to a local installation to build the plugin for that IDE. With no local path, Gradle downloads the 2026.2 SDK by default. Pass `-Pplatform=263` to download the 2026.3 SDK instead.

```powershell
$env:IDEA_HOME = 'C:\Program Files\JetBrains\IntelliJ IDEA 2026.2.0.1'
.\gradlew.bat test buildPlugin sourceDistribution
```

On Linux or macOS run `bash ./gradlew test buildPlugin sourceDistribution`. The installable ZIP is in `build/distributions/`. The source project is in `build/sources/`. The [verification guide](CONTRIBUTING.md#verification) covers tests against the native tools, an isolated IDEA session and JetBrains Plugin Verifier.

## License

The plugin code uses [MIT-0](LICENSE). See [NOTICE](NOTICE) for the Hapanta 1 glyph index, original examples, project marks and Gradle wrapper. The Hapanta marks are excluded from the license grants.
