package org.hapanta.idea.execution

import org.hapanta.idea.manifest.Manifest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class LaunchTest {
    @TempDir
    lateinit var root: Path

    private fun file(path: String, text: String = ""): Path {
        val target = root.resolve(path)
        Files.createDirectories(target.parent)
        return Files.writeString(target, text)
    }

    @Test
    fun nestedLibraryUsesApplicationWithoutCrossingWorkspaceBoundaries() {
        val app = Manifest.parse("package.hap", """⟨entry: "main.Main", tests: "checks"⟩""")
        val library = Manifest.parse("package.hap", """⟨name: "app/views", needs: ⟨entry: "other/entry"⟩⟩""")
        val view = root.resolve("views/panel.hap")
        val local = SourceDirectory(view.parent, false, library, false)
        val workspace = SourceDirectory(root, true, app, false)
        fun target(cmd: HapantaCommand, source: SourceDirectory = local) =
            SourceTargets.forContext(cmd, view, sequenceOf(source, workspace))
        assertEquals(root, target(HapantaCommand.RUN))
        assertEquals(root, target(HapantaCommand.TEST))
        assertEquals(view.parent, target(HapantaCommand.INTEGRATION, local.copy(defaultTests = true)))
        assertEquals(view, target(HapantaCommand.CHECK))
        assertEquals(root.resolve("workspace.hap"), target(HapantaCommand.VERIFY))
        assertEquals(view, target(HapantaCommand.RUN, local.copy(workspace = true)))
    }

    @Test
    fun workspacePlanNeverAllowsRunAndNeverForwardsProgramFlags() {
        val workspace = file("workspace.hap")
        val options = WorkspaceOptions(task = "preview", profile = "ci", jobs = "2", allowRun = true, plan = true)
        val launch = Launch(HapantaCommand.TASK, workspace, root, listOf("private"), listOf("files"), options = options)
        launch.validate()
        assertEquals(
            listOf("build", workspace.toString(), "--target", "preview", "--plan", "--profile", "ci", "--jobs", "2"),
            launch.parameters()
        )
        assertTrue("--allow-run" in launch.copy(options = options.copy(plan = false)).parameters())
        assertThrows(IllegalArgumentException::class.java) {
            launch.copy(options = options.copy(jobs = "65")).validate()
        }
        assertThrows(IllegalArgumentException::class.java) { launch.debugArguments() }
    }

    @Test
    fun runAndDebugUseTheSameInputAndTokens() {
        val main = file("program folder/main.hap")
        val stdin = file("data set.txt")
        val launch = Launch(
            HapantaCommand.RUN,
            main,
            root,
            listOf("a b", "--verbose"),
            listOf("files=read:data set", "argv"),
            stdin
        )
        launch.validate()
        assertEquals(
            listOf(
                "run", main.toString(), "--grant", "files=read:data set", "--grant", "argv",
                "--", "a b", "--verbose",
            ),
            launch.parameters()
        )
        val debug = launch.debugArguments()
        assertEquals(stdin.toString(), debug["stdin"])
        assertEquals(launch.arguments, debug["args"])
        assertEquals(launch.grants, debug["grants"])
        assertEquals(true, debug["stopOnEntry"])
    }

    @Test
    fun integrationAndRestoreFollowReleasedCli() {
        val cmd = Launch(HapantaCommand.INTEGRATION, root, root, listOf("--list"), timings = true)
        assertEquals(
            listOf("test", root.toString(), "--profile", "integration", "--timings", "--", "--list"),
            cmd.parameters()
        )
        assertEquals(
            listOf("fetch", root.toString(), "--locked"),
            cmd.copy(command = HapantaCommand.FETCH, target = file("workspace.hap")).parameters()
        )
    }

    @Test
    fun manifestCommandsKeepTheCorrectScope() {
        val pkg = file("package.hap")
        val workspace = file("workspace.hap")
        assertEquals(pkg, SourceTargets.explicit(HapantaCommand.LINT, pkg))
        assertEquals(pkg, SourceTargets.explicit(HapantaCommand.FORMAT_CHECK, pkg))
        assertEquals(root, SourceTargets.explicit(HapantaCommand.RUN, pkg))
        assertThrows(IllegalArgumentException::class.java) { Launch(HapantaCommand.RUN, workspace, root).validate() }
        val select = WorkspaceOptions(member = "demo/common", dependents = true, profile = "debug", offline = true)
        val launch = Launch(HapantaCommand.CLEAN_PLAN, workspace, root, options = select)
        launch.validate()
        assertEquals(
            listOf(
                "clean", workspace.toString(), "--plan", "--profile", "debug",
                "--package", "demo/common", "--dependents",
            ),
            launch.parameters()
        )
        assertEquals(
            listOf("fetch", root.toString(), "--locked", "--offline"),
            launch.copy(command = HapantaCommand.FETCH).parameters()
        )
    }

    @Test
    fun taskArgumentsAreSeparateAndRequireExplicitExecution() {
        val manifest = file("workspace.hap")
        val options = WorkspaceOptions(
            task = "preview",
            allowRun = true,
            runArguments = listOf("two parts"),
            runGrants = listOf("argv")
        )
        val run = Launch(HapantaCommand.TASK, manifest, root, arguments = listOf("unrelated"), options = options)
        val expected = listOf("build", manifest.toString(), "--target", "preview")
        assertEquals(expected + listOf("--allow-run", "--grant", "argv", "--", "two parts"), run.parameters())
        assertEquals(expected + "--plan", run.copy(options = options.copy(plan = true)).parameters())
        assertEquals(expected, run.copy(options = options.copy(allowRun = false)).parameters())
    }

    @Test
    fun unsupportedDebugOverridesAreNeverSilentlyDropped() {
        val native = NativeOptions(denied = listOf("files"), instructions = InstructionSet.SCALAR)
        val run = Launch(HapantaCommand.RUN, root, root, native = native)
        run.validate()
        assertEquals(listOf("run", root.toString(), "--deny", "files", "--scalar"), run.parameters())
        assertThrows(IllegalArgumentException::class.java) { run.debugArguments() }
        assertThrows(IllegalArgumentException::class.java) { run.copy(grants = listOf("files=read:input")).validate() }
        assertThrows(IllegalArgumentException::class.java) { run.copy(target = file("main.hap")).validate() }
    }

    @Test
    fun archivesNeverInheritLocalGrantsOrProgramResources() {
        val release = ArchiveOptions(version = "2", projectRoles = true, optional = listOf("clock"))
        val launch = Launch(
            HapantaCommand.PACK,
            root,
            root,
            grants = listOf("files=read:local"),
            archive = release,
            output = root.resolve("portable.hir"),
            native = NativeOptions(resources = listOf("internal=local"))
        )
        launch.validate()
        assertEquals(
            listOf(
                "pack", root.toString(), "-o", root.resolve("portable.hir").toString(),
                "--app-version", "2", "--project-roles", "--optional", "clock"
            ), launch.parameters()
        )
        assertThrows(IllegalArgumentException::class.java) {
            launch.copy(output = root.resolve("wrong.exe")).validate()
        }
        assertThrows(IllegalArgumentException::class.java) {
            launch.copy(archive = release.copy(required = listOf("clock"))).validate()
        }
    }
}
