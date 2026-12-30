package org.hapanta.idea.toolchain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/** Native tests are opt-in. Work only in a fresh directory, even with a locally installed compiler. */
abstract class ReleaseFixture {
    @TempDir
    lateinit var root: Path

    protected fun query(vararg args: String, status: Int = 0, cwd: Path = root): String {
        val kit = InstallationLocator().find()
        val out = Files.createTempFile(root, "response", ".json").toFile()
        val process = ProcessBuilder(listOf(kit.compiler.toString()) + args)
            .directory(cwd.toFile()).redirectOutput(out).redirectErrorStream(true).start()
        try {
            assertTrue(process.waitFor(30, TimeUnit.SECONDS), "Compiler query timed out")
            val result = out.readText()
            assertEquals(status, process.exitValue(), "hapanta ${args.joinToString(" ")}\n${result.take(1000)}")
            return result
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }
}
