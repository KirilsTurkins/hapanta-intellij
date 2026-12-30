package org.hapanta.idea.testing

import org.hapanta.idea.language.HeadingKind
import org.hapanta.idea.language.ModuleHeadings
import org.hapanta.idea.manifest.Manifest
import java.io.IOException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.Path

/** Failure records carry a position. For a pass, index the titles in the selected test module once. */
internal class AssertionLocations(private val target: Path, private val directory: Path) {
    private val declarations by lazy { readTitles() }

    fun location(result: AssertionOutput.Result): String? {
        val match = result.failure?.let(diagnostic::find)
        if (match != null) {
            val path = try {
                directory.resolve(match.groupValues[1]).normalize()
            } catch (_: InvalidPathException) {
                return null
            }
            return url(path, match.groupValues[2])
        }
        return declarations[result.title]
    }

    private fun readTitles(): Map<String, String?> = try {
        val file = if (Files.isDirectory(target)) testModule() else target
        if (file == null || Files.size(file) > MAX_BYTES) emptyMap() else {
            val titles = mutableMapOf<String, String?>()
            ModuleHeadings.scan(Files.readString(file)) { heading ->
                if (heading.kind != HeadingKind.TEST) return@scan
                // A repeated title has no unique navigable source.
                val title = heading.name
                titles[title] = if (title in titles) null else url(file, heading.line.toString())
            }
            titles
        }
    } catch (_: IOException) {
        emptyMap()
    }

    private fun testModule(): Path? {
        val file = target.resolve("package.hap")
        if (Files.size(file) > MAX_BYTES) return null
        val name = Manifest.parse("package.hap", Files.readString(file)).root?.value("tests") ?: "tests"
        if (name.isBlank() || name.any { it.isISOControl() || it in "/\\:" }) return null
        return try {
            target.resolve("$name.hap")
        } catch (_: InvalidPathException) {
            null
        }
    }

    private fun url(path: Path, line: String) = "file://${path.toString().replace('\\', '/')}:$line"

    private companion object {
        const val MAX_BYTES = 8 * 1024 * 1024
        val diagnostic = Regex("""^(?:hapanta: )?(.+\.hap):(\d+):\d+:""")
    }
}
