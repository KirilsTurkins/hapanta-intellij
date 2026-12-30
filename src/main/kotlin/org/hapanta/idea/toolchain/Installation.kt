package org.hapanta.idea.toolchain

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path

internal enum class CompanionTool(val command: String, val title: String) {
    LSP("lsp", "Language server"),
    DAP("dap", "Debug adapter"),
    FMT("fmt", "Formatter"),
    LINT("lint", "Linter"),
}

internal data class Installation(val compiler: Path) {
    private val suffix = if (compiler.fileName.toString().endsWith(".exe", true)) ".exe" else ""

    fun executable(tool: CompanionTool) = compiler.resolveSibling("hapanta-${tool.command}$suffix")

    fun has(tool: CompanionTool) = isExecutable(executable(tool))
}

internal class InstallationException(message: String) : Exception(message)

private fun isExecutable(path: Path) = path.isAbsolute && Files.isRegularFile(path) && Files.isExecutable(path)

/** All companions must come from the same installation. Never search an opened project for executables. */
internal class InstallationLocator(
    private val environment: Map<String, String> = System.getenv(),
    private val home: Path = Path.of(System.getProperty("user.home")),
    private val windows: Boolean = File.separatorChar == '\\',
) {
    private val binary = if (windows) "hapanta.exe" else "hapanta"

    fun find(override: String = ""): Installation {
        val configured = override.trim().ifEmpty { environment["HAPANTA_EXECUTABLE"].orEmpty().trim() }
        if (configured.isNotEmpty()) {
            val path = parse(configured)
            if (path == null || !path.isAbsolute) throw InstallationException("Choose the absolute path to $binary.")
            if (!isExecutable(path)) throw InstallationException("Cannot run the selected compiler at $path.")
            return installation(path)
        }

        val found = candidates().firstOrNull(::isExecutable)
            ?: throw InstallationException("Install Hapanta 1 or choose $binary in Hapanta settings.")
        return installation(found)
    }

    // A PATH shim can point to the compiler while the companions and standard/
    // remain in the installation. Keep them together after resolving the link.
    private fun installation(path: Path): Installation = try {
        Installation(if (Files.isSymbolicLink(path)) path.toRealPath() else path.normalize())
    } catch (error: IOException) {
        throw InstallationException("Cannot resolve the compiler at $path. ${error.message}")
    }

    private fun candidates(): Sequence<Path> = sequence {
        val path = environment["PATH"].orEmpty()
        for (dir in path.split(if (windows) ';' else ':')) {
            val folder = parse(dir) ?: continue
            if (folder.isAbsolute) yield(folder.resolve(binary))
        }

        if (windows) {
            val local = environment["LOCALAPPDATA"]?.let(::parse) ?: home.resolve("AppData/Local")
            yield(local.resolve("Programs/Hapanta/1/$binary"))
        } else {
            yield(home.resolve(".local/share/hapanta/1/$binary"))
            yield(home.resolve(".local/bin/$binary"))
            yield(Path.of("/opt/homebrew/bin/$binary"))
            yield(Path.of("/usr/local/bin/$binary"))
            yield(Path.of("/usr/bin/$binary"))
        }
    }

    private fun parse(path: String): Path? = try {
        Path.of(path.trim().removeSurrounding("\""))
    } catch (_: InvalidPathException) {
        null
    }
}
