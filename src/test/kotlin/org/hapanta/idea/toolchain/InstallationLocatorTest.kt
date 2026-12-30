package org.hapanta.idea.toolchain

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class InstallationLocatorTest {
    @TempDir
    lateinit var root: Path

    private fun executable(path: String): Path {
        val file = root.resolve(path)
        Files.createDirectories(file.parent)
        Files.createFile(file)
        file.toFile().setExecutable(true)
        return file
    }

    @Test
    fun projectSettingPrecedesEnvironmentAndNeitherFallsBackToAnotherInstallation() {
        val env = executable("kit with spaces/hapanta.exe")
        val selected = executable("mine/hapanta.exe")
        executable("kit with spaces/hapanta-lsp.exe")
        val locator = InstallationLocator(mapOf("HAPANTA_EXECUTABLE" to env.toString()), root, true)
        assertTrue(locator.find().has(CompanionTool.LSP))
        assertEquals(selected, locator.find(selected.toString()).compiler)
        assertFalse(locator.find(selected.toString()).has(CompanionTool.LSP))
        assertThrows(InstallationException::class.java) { locator.find("missing") }
    }

    @Test
    fun releaseDefaultsDoNotNeedAShellRestart() {
        val compiler = executable("Programs/Hapanta/1/hapanta.exe")
        val windows = InstallationLocator(mapOf("LOCALAPPDATA" to root.toString(), "PATH" to ";.;relative"), root, true)
        assertEquals(compiler, windows.find().compiler)
        val posix = executable(".local/share/hapanta/1/hapanta")
        executable(".local/share/hapanta/1/hapanta-dap")
        val linux = InstallationLocator(emptyMap(), root, false)
        assertEquals(posix, linux.find().compiler)
        assertTrue(linux.find().has(CompanionTool.DAP))
    }
}
