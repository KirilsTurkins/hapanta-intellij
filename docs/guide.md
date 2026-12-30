# Using Hapanta in IntelliJ IDEA

[Install](../README.md#install) · [Editor](#write-and-read-code) · [Library](#browse-the-standard-library) · [Run and test](#run-and-test) · [Debug](#debug) · [Workspaces](#work-with-packages-and-workspaces) · [Services](#develop-an-http-service) · [Distribution](#build-and-inspect-archives) · [Troubleshooting](#troubleshooting)

## Start a project

Choose **File → New → Project → Hapanta**. Select a terminal application, a native desktop application or an HTTP service. The wizard uses the installed `hapanta new` templates. It refuses to overwrite conflicting names. Choose **Empty project** to start without a compiler.

The wizard opens the starter’s `README.md` and `main.hap`. The README explains the project tasks and setup. Replace the sample application icon with your own mark before distributing the project.

To work on existing code, open the directory that contains `workspace.hap` or the parent directory of a standalone program. Use **New → Hapanta File** in the Project view to add a source file, program or test module. Use UTF-8 and LF line endings.

IntelliJ project trust controls whether the plugin can invoke the compiler and its tools. Local features such as syntax colors, paired delimiters, glyph help and templates work without running Hapanta.

### Connect the tools

Go to **Settings → Languages & Frameworks → Hapanta** and click **Check Installation**. The plugin looks for the compiler in this order.

1. The absolute path in the project's **Compiler** field.
2. The `HAPANTA_EXECUTABLE` environment variable inherited by IDEA.
3. Absolute directories in `PATH`.
4. The per-user installation under `%LOCALAPPDATA%\Programs\Hapanta\1` on Windows or `~/.local/share/hapanta/1` on Unix. Common Unix binary directories are checked too.

Choose `hapanta` or `hapanta.exe` itself. The plugin looks beside that executable for `hapanta-lsp`, `hapanta-dap`, `hapanta-fmt`, `hapanta-lint` and the `standard` directory. **Check Installation** shows tool versions and the host CPU report. Clear the Compiler field to resume automatic discovery. The [Hapanta 1 installer](https://github.com/KirilsTurkins/hapanta/releases/tag/hapanta-1) includes all four tools as installation options.

## Write and read code

### Enter glyphs

Type **backtick twice** to open **Search Glyphs**, or choose **Tools → Hapanta → Search Glyphs…**. The default shortcut is **Ctrl+Alt+G**. Try `multiply`, `shape` or `U+00D7`. Use the arrow keys to browse examples and press Enter to insert. Select text first and choose a pair such as `⟨⟩` to wrap it. Escape cancels the picker.

![The glyph picker showing shortcuts, the Unicode value and two uses of multiplication](images/glyphs.png)

For direct input, press backtick once followed by a key. Shift matters. A pair wraps the selection at each caret. Backtick followed by Space leaves a literal backtick. You can turn off direct input in Hapanta settings.

| Key | Inserts | Key | Inserts | Key | Inserts |
| --- | --- | --- | --- | --- | --- |
| `[` | ← | `{` | ⇐ | `q` | ⎕ |
| `*` | × | `%` | ÷ | `;` | ⍝ |
| `r` | ⍴ | `i` | ⍳ | `t` | ⍉ |
| `,` | ‿ | `.` | ⋄ | `R` | ⟨⟩ |
| `L` | ⊨ | `f` | ∷ | `G` | ▦ |

Hover a glyph or invoke **Describe Glyph at Caret** for its meaning. Adjust colors under **Editor → Color Scheme → Hapanta**.

### Expand a live template

Type a shortcut in a Hapanta file and press your live template expansion key, normally Tab. Tab moves between fields. Edit the templates under **Editor → Live Templates → Hapanta**.

| Write | Shortcuts |
| --- | --- |
| Entry point, shared equation, dyad, request | `hmain`, `hverb`, `hdyad`, `hreq` |
| Test, law, console output | `htest`, `hlaw`, `hprint` |
| Record, guard, continuation | `hrec`, `hguard`, `hbind` |
| Fold on an axis, GPU-preferred region | `hfold`, `hgpu` |
| Package and workspace manifests | `hpkg`, `hws` |

### Explore a program

Open [readings.hap](../examples/readings.hap). The label `∷ ℤ[3]` next to `counts` means the compiler inferred a vector of three integers. Inferred labels are inlays. Copying or saving the source leaves them out. You can turn them off for the project in Hapanta settings or manage the provider under **Editor → Inlay Hints**.

Try **Go to Declaration** on `Hourly`, **Find Usages** on `readings` and **Call Hierarchy** on an equation. The [language server](https://github.com/KirilsTurkins/hapanta/blob/hapanta-1/tools/lsp/README.md) searches open documents for references and direct calls. It can also return a known declaration from a closed dependency.

To explore files you haven’t opened, use **Navigate → Symbol**. The project index covers top-level values, equations, overloads and named tests. For a specific binding, place the caret on its declaration or use and select **Tools → Hapanta → Find Project Usages**. The compiler checks files containing that name and filters out unrelated declarations. A diagnostic in a candidate file can make the results incomplete.

### Rename a binding

Use **Refactor → Rename** on a parameter, value or equation. Choose a name of the same kind. The plugin checks the proposed source with the compiler and verifies that references still resolve to their intended declarations. For a shared binding or overload set, review the changed files in the diff viewer and choose **Apply Rename**. All overloads belonging to that binding change together.

![Rename preview comparing a qualified call before and after the edit](images/rename.png)

The preview above changes `here.readings.Hourly` and preserves the local `Hourly` equation. Rename covers indexed project sources. Consumers outside the project can still depend on the old name. Resolve reported compiler errors first. The plugin cancels the edit if the checked documents change. One Undo reverses the entire rename.

### Check and format

- The language server checks open documents while you type. If it is disabled or unavailable, the plugin can use compiler inspection for source diagnostics. Unsaved source and open edits in dependencies are included.
- Save to run the linter. Use **Show Context Actions** to ignore a confirmed unused parameter with `_`, add documentation, repair whitespace, convert CRLF to LF or suppress an eligible warning on one line. **Change test title…** helps fix empty or duplicate titles. The **Lint warnings** section of Hapanta settings controls individual rules for both the editor and **Lint Current File**.
- **Code → Reformat Code** runs the installed formatter on a temporary copy of the current document. Apply it to the whole file. Hapanta 1 normalizes blank lines and the final line feed. **Check Formatting** reports differences without editing the buffer.

## Browse the standard library

Open **Tools → Hapanta → Browse Standard Library**. Type `std.ui.Run` in **Symbols**. The details pane shows its signature, effect and documentation. Choose **Bindings** to follow native calls such as `native.window.Open` to their implementation. **Open source** jumps to the installed declaration.

Switch to **Modules** for introductory comments, **Packages** for dependencies or **Helpers** for internal functions and their callers. The helper list loads on demand and can take a few seconds. Everything comes from the selected local installation.

In the desktop starter, hover `ui` in `std.ui.Run` for the module introduction, then `Run` for the member’s documentation. **Show in Standard Library** follows the same distinction and opens the corresponding entry in the tool window.

## Run and test

Click the gutter triangle beside `Main`, or select a source file or package and open the **Hapanta** context menu. **Check**, **Build**, **Explain IR**, **List Standard Library Usage** and **List Native Bindings in Use** are also available through **Tools → Hapanta**.

Click the gutter triangle at a test title to run its test module. Hapanta 1 runs the full target and stops at the first failing assertion. File and package tests appear in IDEA's test tree. Double-click an assertion to open its source when a location is available. Workspace tests and integration programs use the ordinary console so you can read the original combined output.

To repeat a command, create a **Hapanta** configuration under **Run → Edit Configurations…**. Select a command first. The fields change with the target.

| Target | When to use it |
| --- | --- |
| A source file | Check a helper, run a standalone program or test one module. |
| A package directory or `package.hap` | Launch the declared application, run package tests or build a library. |
| `workspace.hap` | Work across packages, choose a profile or run a named task. |

Relative targets and working directories start at the project root. With the working directory blank, the plugin uses the target directory. Quote an argument or a complete `name=file` pair that contains spaces. Separate launch grants with spaces. Grant only the roles your program needs.

### Inspect native code

- **Compiler options** lets you constrain CPU instructions, disable optimization or choose GPU diagnostics. Trace reports device selection. Probe tries eligible hardware paths.
- **Explain IR** can show the intermediate representation before and after optimization. Select **Use the assertion test entry** in Explain or Build to examine tests.
- **Compile kernels to an object file** takes a source file and an output path. Enable **Show kernel IR** to see how the compiler lowered the kernels.
- **Build** can include debug checkpoints and write a separate debug map. For a package, expand **Development profile and resources** to omit a role, select a peer project or supply extra resources.

## Debug

1. Save [readings.hap](../examples/readings.hap) and click the gutter beside the line that prints `summary` to add a breakpoint.
2. Start **Debug Program**. If **Stop on entry** is checked, resume to the breakpoint.
3. Expand `summary` in Variables. Add `summary.total` to Watches. It should show `32`.
4. To stop inside the calculation, open **Run → View Breakpoints…**, click **+**, choose **Hapanta function breakpoints** and enter `Hourly`. Restart debugging. Use **Step Over**, **Step Into** and **Step Out** to follow execution.

The [Hapanta 1 debug adapter](https://github.com/KirilsTurkins/hapanta/blob/hapanta-1/tools/dap/README.md) follows the main thread at statement boundaries. Breakpoints are unconditional. Add one function name per breakpoint and qualify it with its module when necessary. IDEA 2026.2 sends function breakpoints at session start. Watches read values from the paused snapshot, including fields and previewed elements such as `cart.items[1]`. They cannot execute expressions. Array previews show up to 64 cells per level.

Debug launches accept a working directory, arguments, grants and a standard input file. Without a file, the adapter supplies immediate EOF. Use a separate Run configuration for denied roles, peer projects, extra resources, instruction set overrides or disabled optimization.

## Work with packages and workspaces

Open **Tools → Hapanta → Show Workspace**. Select a package to find its entry point, tests or exposed modules. **Inspect resources** checks the declared files and adds them to the tree. Open an item with Enter or a double-click. Select a target to see prerequisites and preview a plan.

| Workspace | Standard library |
| --- | --- |
| ![Desktop workspace with the build-debug target selected](images/workspace.png) | ![Filtering the standard library to read std.ui.Run](images/library.png) |

In `package.hap` and `workspace.hap`, invoke code completion to insert fields and discover local paths, package names, profiles and tasks in context. Use Quick Documentation on a field or Go to Declaration on a local reference. For a typo such as `memebrs`, open **Show Context Actions** to accept a correction when the intended field is unambiguous. Keep `workspace.lock` under version control when you depend on published libraries.

Choose **Build workspace target** in a run configuration and select `workspace.hap`. The target, profile and package lists use the local manifests. For example, the desktop starter’s `build-debug` target runs the headless tests before building with debug checkpoints.

![Desktop workspace target and plan controls](images/target.png)

- **Verify Workspace** checks the workspace. Use a named configuration to select a profile, package, dependents, worker count or continued execution of independent steps after a failure.
- **Preview plan** omits permission to run programs, target arguments and grants. A task that launches a program requires explicit permission to do so. Review its prerequisites before allowing execution. Changing the command, selected workspace or target name clears this permission.
- **Restore Locked Dependencies** uses `fetch --locked`. Select **Use only the local cache** in a configuration for offline restoration. Accept changed dependencies deliberately with the CLI.
- **Preview Cleanup** always asks the compiler for a plan. It leaves files in place.

## Develop an HTTP service

The HTTP starter includes offline service tests and API fixtures. Open **Show Workspace**, choose the `check-api` target and click **Run target**. You can run these tests before setting up a database or enrolling an account.

To try the service locally, read the generated setup guide, save your changes and expand the application package. Choose **Local development**. These controls reflect the selected package’s grants in `workspace.hap`.

![Backend starter with development grants and local operations](images/backend.png)

1. Review `change.hap`. **Plan Schema…** runs that project code with migration access and writes a review checksum under `state/control/`. Check the version, steps, lock and rollback information.
2. **Apply Migration…** asks for confirmation and checks the saved review marker before launching the migration. If another plan has replaced the marker, plan again. Custom operators with a different output format can use the CLI to apply changes.
3. Check the listed rights before choosing **Enroll My Account…**. This changes the local development profile for the current operating system account. **List Accounts…** and **Revoke My Enrollment…** operate on that same project.
4. Choose **Run** on the package. Follow the generated README for local sign-in and the health endpoints. Enter approval codes only in the Hapanta CLI. Keep them out of saved run configurations.

**Back Up Database…** runs the project’s backup operator. Queue profiles also expose **Inspect Jobs…**, which runs `jobs.hap` with operator access. Use the CLI for recovery and job replay. Keep the entire operational `state/` directory private. The wizard excludes it from indexing for the HTTP starter.

## Build and inspect archives

In a Hapanta run configuration, choose **Build source library (.hlib)** and supply a package, version and optional output file. For an application, choose **Pack portable application (.hir)** and review the application ID, roles, resources and notices. Keep a private source map separate from anything you distribute.

Open a generated file or choose **Tools → Hapanta → Inspect Library or Release…**. The read-only viewer asks Hapanta to inspect the archive and lets you search its contents. It does not launch the application. Packing creates an unsigned local release. See [Hapanta packages and releases](https://github.com/KirilsTurkins/hapanta/blob/hapanta-1/docs/guides/packages.md).

![Read-only application inventory with publisher information, roles and release identity](images/release.png)

**Check**, **Build**, **Run** and **Explain IR** accept a `.hir` target. For a trusted local build, select **Allow an unsigned application for local development**. Changing the command or target clears that choice.

On Windows, choose **Bundle local Windows application (.exe)** and supply the `.hir`, output path and unsigned development permission. Choose desktop or managed deployment to match the intended host. Use the [Hapanta distribution workflow](https://github.com/KirilsTurkins/hapanta/blob/hapanta-1/docs/implementation/distribution.md) for signing and publishing.

## Troubleshooting

| Symptom | Check |
| --- | --- |
| No completion or diagnostics | Verify project trust, the compiler path and the language server in **Check Installation**. After installing tools, choose **Tools → Hapanta → Restart Language Server**. |
| Find Usages misses a caller | Use **Find Project Usages** to include unopened project files. Restore locked dependencies if the compiler cannot resolve them. |
| No lint warnings | Save the file, check that `hapanta-lint` is installed and review the warning switches. |
| A glyph is missing | Set an editor fallback font with APL and mathematical symbols in IDEA. The picker also tries installed fallback fonts. |
| A breakpoint is skipped | Set it on an executable statement in the saved file. Comments and manifest fields have no checkpoints. |
| IDEA starts the wrong compiler | Check the project override, `HAPANTA_EXECUTABLE` and `PATH` in the environment used to launch IDEA. |
