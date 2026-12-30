package org.hapanta.idea.execution

import org.hapanta.idea.execution.HapantaCommand.*
import org.hapanta.idea.toolchain.ReleaseFixture
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import org.junit.jupiter.api.condition.EnabledOnOs
import org.junit.jupiter.api.condition.OS
import java.nio.file.Files
import java.nio.file.Path

@EnabledIfSystemProperty(named = "hapanta.test.release", matches = "true")
class NativeLaunchContractTest : ReleaseFixture() {
    private fun execute(launch: Launch): String {
        launch.validate()
        return query(*launch.parameters().toTypedArray())
    }

    private fun program() = Files.copy(Path.of("examples/readings.hap"), root.resolve("readings.hap"))

    @Test
    fun compilerAcceptsKernelObjectsTestImagesAndDebugMaps() {
        val file = program()
        val check = Launch(BINDINGS, file, root)
        assertTrue("native.console.Print" in execute(check))
        val testImage = root.resolve(if (BuildHost.windows) "test.exe" else "test-program")
        val tests = check.copy(command = BUILD, output = testImage, native = NativeOptions(tests = true))
        execute(tests)
        assertTrue(Files.size(testImage) > 0)
        execute(tests.copy(command = EXPLAIN, output = null))
        val map = root.resolve("debug map.json")
        val debug = NativeOptions(debugBuild = true, debugMap = map)
        execute(check.copy(command = BUILD, native = debug))
        assertTrue(Files.size(map) > 0)
        val grid = Files.writeString(root.resolve("grid.hap"), "Double n∷i32 ⇐ n × 2i32\n")
        val obj = root.resolve(if (BuildHost.windows) "grid.obj" else "grid.o")
        execute(Launch(KERNELS, grid, root, output = obj, native = NativeOptions(kernelIr = true)))
        assertTrue(Files.size(obj) > 0)
    }

    @Test
    fun unsignedDevelopmentApplicationCanBeCheckedAndRunWithExplicitConsent() {
        val hir = pack()
        val local = Launch(CHECK, hir, root, grants = listOf("stdout"), native = NativeOptions(allowUnsigned = true))
        execute(local)
        assertEquals("⟨samples: 3, total: 32⟩", execute(local.copy(command = RUN)).trim())
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    fun bundleDesktopApplicationWithoutStartingIt() {
        val app = root.resolve("Readings.exe")
        val options = NativeOptions(allowUnsigned = true, deployment = Deployment.DESKTOP)
        execute(Launch(BUNDLE, pack(), root, output = app, native = options))
        assertTrue(Files.size(app) > 0)
    }

    private fun pack(): Path {
        val hir = root.resolve("Readings.hir")
        execute(Launch(PACK, program(), root, output = hir, archive = ArchiveOptions(required = listOf("stdout"))))
        return hir
    }
}
