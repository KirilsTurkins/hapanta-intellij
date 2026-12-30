package org.hapanta.idea.execution

import org.hapanta.idea.execution.HapantaCommand.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class CommandTargetTest {
    @TempDir
    lateinit var root: Path

    @Test
    fun changingAnApplicationBuildToTestsStripsLocalRolesResourcesAndDeployment() {
        val native = NativeOptions(
            tests = true, debugBuild = true, debugMap = root.resolve("private.json"), peer = root,
            denied = listOf("clock"), resources = listOf("r=data.bin"), deployment = Deployment.MANAGED,
        )
        val launch = Launch(BUILD, root, root, grants = listOf("files"), native = native)
        launch.validate()
        assertEquals(listOf("build", root.toString(), "--tests"), launch.parameters())
        assertEquals(listOf("explain", root.toString(), "--ir", "--tests"), launch.copy(command = EXPLAIN).parameters())
        assertFalse(launch.scope.canBuildDebug)
        assertFalse(launch.scope.grants)
    }

    @Test
    fun releaseConsentIsSpecificToHirAndCannotEnableDebug() {
        val app = Files.createFile(root.resolve("sample.hir"))
        val source = Files.createFile(root.resolve("sample.hap"))
        val run = Launch(RUN, app, root, native = NativeOptions(resources = listOf("ignored=demo")))
        run.validate()
        assertEquals(listOf("run", app.toString()), run.parameters())
        assertThrows(IllegalArgumentException::class.java) { run.debugArguments() }
        val allowed = run.copy(native = NativeOptions(allowUnsigned = true))
        assertEquals(listOf("run", app.toString(), "--allow-unsigned"), allowed.parameters())
        assertEquals(listOf("run", source.toString()), allowed.copy(target = source).parameters())
        for (command in listOf(TEST, PACK, KERNELS, INTEGRATION, LIBRARY, LINT, VERIFY)) {
            assertThrows(IllegalArgumentException::class.java) { allowed.copy(command = command).validate() }
        }
        val bundle = run.copy(command = BUNDLE, output = root.resolve("Sample.exe"))
        assertThrows(IllegalArgumentException::class.java) { bundle.validate() }
        assertThrows(IllegalArgumentException::class.java) { bundle.copy(target = source).validate() }
    }

    @Test
    fun diagnosticOptionsStayOnApplicableLaunches() {
        val source = Files.createFile(root.resolve("main.hap"))
        val map = root.resolve("private data/map.json")
        val run =
            Launch(RUN, source, root, native = NativeOptions(gpu = GpuMode.TRACE, debugBuild = true, debugMap = map))
        assertEquals(listOf("run", source.toString(), "--gpu-trace"), run.parameters())
        assertThrows(IllegalArgumentException::class.java) { run.debugArguments() }
        val build = run.copy(command = BUILD)
        assertEquals(
            listOf("build", source.toString(), "--gpu-trace", "--debug", "--debug-map", map.toString()),
            build.parameters()
        )
        assertThrows(IllegalArgumentException::class.java) { build.copy(output = map).validate() }
        assertEquals(listOf("explain", source.toString(), "--ir"), run.copy(command = EXPLAIN).parameters())
        val workspace = Files.createFile(root.resolve("workspace.hap"))
        assertEquals(listOf("build", workspace.toString()), build.copy(target = workspace).parameters())
        assertThrows(IllegalArgumentException::class.java) { run.copy(command = VERIFY).validate() }
    }

    @Test
    fun kernelObjectsHaveSeparateOutputsAndNeverInheritGrants() {
        val source = Files.createFile(root.resolve("kernel.hap"))
        val obj = root.resolve("kernel.o")
        val launch = Launch(KERNELS, source, root, grants = listOf("files"), native = NativeOptions(kernelIr = true))
        assertThrows(IllegalArgumentException::class.java) { launch.validate() }
        assertThrows(IllegalArgumentException::class.java) { launch.copy(output = source).validate() }
        val valid = launch.copy(output = obj)
        valid.validate()
        assertEquals(listOf("kernels", source.toString(), "-o", obj.toString(), "--ir"), valid.parameters())
    }
}
