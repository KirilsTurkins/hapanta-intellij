# Contributing to Hapanta for IntelliJ IDEA

Start with the [user guide](docs/guide.md) and [example program](examples/readings.hap). The compiler, language server, debugger, formatter and linter in [Hapanta 1](https://github.com/KirilsTurkins/hapanta/tree/hapanta-1) define the behavior of this release.

## Development setup

Use JDK 25 for Gradle. Open the repository as a Gradle project and use the checked-in wrapper. Point `IDEA_HOME` or `-PideaHome=…` at the directory containing `bin`, `lib` and `build.txt`, or `Contents` on macOS. A local installation selects its own platform automatically. Without one, Gradle downloads the SDK for `-Pplatform`.

| Platform | SDK | Debugger integration |
| --- | --- | --- |
| `262` (default) | 2026.2.0.1 | [IDEA 2026.2 adapter](src/idea262/kotlin/org/hapanta/idea/debug) sends enabled function breakpoints on initialization. |
| `263` | 2026.3.2 | [IDEA 2026.3 adapter](src/idea263/kotlin/org/hapanta/idea/debug) registers a native function breakpoint type. |

Both variants share the [launch code and line breakpoints](src/main/kotlin/org/hapanta/idea/debug). The DAP descriptor and protocol classes differ between these SDKs. Each ZIP declares its own IDEA build range. Keep the upper bound despite the Gradle plugin’s general advice to allow forward compatibility.

```powershell
$env:IDEA_HOME = 'C:\Program Files\JetBrains\IntelliJ IDEA 2026.2.0.1'
.\gradlew.bat test
.\gradlew.bat runIde
```

On Unix use `bash ./gradlew` in place of `.\gradlew.bat`. The test suite runs without a Hapanta installation by default. To work with the released tools, install the compiler and all four companions. Set `HAPANTA_EXECUTABLE` to an absolute compiler path if the kit is outside the [discovery locations](docs/guide.md#connect-the-tools). The native tests and sandbox do not read settings from your personal IDE profile.

## Verification

Run the following checks with each supported local IDE before distributing the ZIPs.

```powershell
.\gradlew.bat -PwithHapanta test verifyPluginProjectConfiguration verifyPluginStructure buildPlugin sourceDistribution ideSmoke verifyPlugin
```

| Task | Coverage and evidence |
| --- | --- |
| `test` | JUnit tests for scanner boundaries, command construction, parsing, edits, paths and tree events. See `build/reports/tests/test/`. |
| `test -PwithHapanta` | Adds native contract tests against the selected kit, including executable glyph examples, the full standard catalog, generated starters, schema reviews, project search, rename, lint and distribution formats. A missing kit fails this suite. |
| `verifyPluginProjectConfiguration` and `verifyPluginStructure` | Validate the build settings, descriptor and archive layout. |
| `buildPlugin` | Produces the installable ZIP in `build/distributions/`. |
| `sourceDistribution` | Packages project sources, documentation, examples, the wrapper and CI in `build/sources/`. Keep the inclusion list explicit when adding a top-level directory. |
| `ideSmoke` | Requires a local `IDEA_HOME` or `-PideaHome` and a graphical session. Starts the installed IDEA with the built ZIP and a separate test plugin. Exercises live editors, language and debug sessions, multi-file Undo, test results, the project wizard, local schema planning and archives. See `result.txt`, `log/idea.log` and `screenshots/` under `build/ideSmoke-<build number>/`. |
| `verifyPlugin` | Checks binary compatibility against the configured IDE. See `build/reports/pluginVerifier/`. The verifier uses bundled dependencies offline. Gradle itself still downloads missing build inputs. |

The [CI workflow](.github/workflows/check.yml) builds both platform variants on Linux with the release installer and verifies each against its SDK. Run the separate graphical check locally. The LSP and DAP integrations depend on experimental IntelliJ APIs. Repeat verification on a new platform build before claiming support for it. Inspect the verifier's usage report as well as the exit status.

To check a ZIP against a different patch release of the same IDEA line, keep the baseline `IDEA_HOME` and pass `-PtestIdeaHome=…` to `ideSmoke verifyPlugin`. Only the test host changes. Each build number has a separate sandbox.

### Test layout

- `src/test/kotlin/org/hapanta/idea` mirrors the features. Unit tests work on values and temporary files. Opt-in tests extend `ReleaseFixture` and carry the release condition on each concrete class.
- The `smoke` package drives IDEA through its own APIs. [The sandbox task](gradle/ide-smoke.gradle.kts) packages only those checks and [their descriptor](src/ideSmoke/resources/META-INF/plugin.xml) as a second plugin. Production builds contain neither test code nor a startup hook.
- Refresh the screenshots in `docs/images` from a successful sandbox run after visible changes. Use examples without personal directories, machine details or private project data.

## Where a feature belongs

Start in [the Kotlin source tree](src/main/kotlin/org/hapanta/idea). Each feature owns its model, IntelliJ integration and tests. Keep rules and report readers callable from a unit test without starting IDEA. Register adapters in [plugin.xml](src/main/resources/META-INF/plugin.xml).

| Area | Responsibility |
| --- | --- |
| `language`, `editor`, `glyphs`, `formatting` | UTF-16 scanner and PSI groups, color keys, editing actions, keyboard input, documentation and formatting. |
| `toolchain`, `settings` | Installation lookup, trusted process launch, cancellation, project preferences and tool status. |
| `lsp`, `analysis` | Server lifecycle, semantic colors, immutable snapshots, report decoding, diagnostics and inferred forms. |
| `navigation`, `refactoring` | Symbol and identifier indexes, compiler-checked project references, rename verification, diff preview and one undoable edit. |
| `manifest`, `project` | Partial manifest records, contextual suggestions, navigation and staged project generation. |
| `execution`, `testing`, `debug` | Command models, configuration persistence, actions, console links, test events and adapter launch. |
| `workspace`, `library`, `archive` | Workspace queries, local development commands, installed library catalogs and read-only distribution inspection. |
| `toolwindow`, `ui` | Tool window lifecycle and shared Swing controls for searches, background queries and detail panes. |

### Contracts worth preserving

1. **One launch path.** Resolve tools through `HapantaToolchain`. Pass individual arguments, check project trust and keep compiler work outside the event dispatch thread and read actions. Menus, workspace targets and run configurations share `Launch`. Interactive development operations stay in `DevelopmentDialog` so they never become repeatable Run configurations. Verify the argument list before adding a control to `HapantaRunEditor`.
2. **Coordinates have units.** IDEA uses UTF-16 offsets. Compiler reports may carry both scalar and UTF-16 columns. Lint and console coordinates count Unicode scalars. Convert in `SourceText` and test with a supplementary character before the target. Inspection snapshot lengths count UTF-8 bytes.
3. **Editing is versioned.** Capture immutable document contents under read access, release the lock, run the tool, then verify the source is current before editing. A refactoring checks every affected binding and applies one undoable change. Keep previews, formatting and project generation away from user files until validation succeeds.
4. **Permissions are explicit.** Separate local launch grants, roles for distribution and workspace task permission. A plan must never forward grants, arguments or `--allow-run`. Dependency restoration honors the lock. Archive inspection only reads metadata.
5. **Follow the release.** Compare `hapanta inspect --language` against `LanguageFacts` and [glyphs.tsv](src/main/resources/glyphs.tsv). Rows contain spelling, reading, category, description, example, Unicode values and zero or more single-character shortcuts. Keep spellings in release order. Check `hapanta new --list` and `hapanta lint --list-rules` before updating starter or warning choices. Update [NOTICE](NOTICE) if the attributed material changes.

### Changing navigation or refactoring

`ModuleHeadings` feeds the symbol index, test locations and gutter actions. `IdentifierIndex` narrows project searches to files containing a complete Hapanta name. Both indexes use only file contents. Bump the relevant index version when changing token boundaries, which keys are recorded or the binary representation of a location.

`ProjectReferences` asks the compiler which identifiers refer to the selected binding. Both Find Project Usages and Rename use those results. Keep the stages of a rename separate.

1. Capture documents under read access. Include unsaved documents even when they have no open editor.
2. Build each `BindingEdit` against the original text. Send all proposed texts as overlays in every compiler batch. Compare declaration and reference bindings, including positions shifted by longer or shorter names.
3. Preview shared changes with IntelliJ’s diff viewer. Check all versions again inside the write command before changing the first document. Cover stale edits, name capture, same-spelling declarations and one Undo in tests.

Use UTF-8 and the project's [.editorconfig](.editorconfig). When fixing a regression, add the smallest test that reproduces it. Exercise the installed IDE as well when the issue involves focus, selection, event ordering, process output or document lifetimes.
