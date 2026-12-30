package org.hapanta.idea.library

import java.nio.file.InvalidPathException
import java.nio.file.Path

internal data class NativeSite(val file: Path, val line: Int)

internal data class NativeBindings(val calls: List<String>, val declarations: List<NativeSite>) {
    companion object {
        private val heading = Regex("""// (.+\.(?:cpp|hpp)):(\d+)""")

        /** The bindings report includes transitive calls. Only direct providers may have source headings. */
        fun calls(name: String, report: String): List<String> {
            val row = report.lineSequence().firstOrNull { it.startsWith("$name  ") }
                ?: throw IllegalArgumentException("Hapanta did not report bindings for $name.")
            return row.split("  ").drop(2).filter { it.startsWith("native.") }.distinct()
        }

        /** Only navigate to locations inside the installed native source tree. */
        fun sites(directory: Path, source: String): List<NativeSite> = source.lineSequence().mapNotNull { line ->
            if (!line.startsWith("// ")) return@mapNotNull null
            val match = heading.matchEntire(line) ?: return@mapNotNull null
            val path = try {
                Path.of(match.groupValues[1]).normalize()
            } catch (_: InvalidPathException) {
                return@mapNotNull null
            }
            val number = match.groupValues[2].toIntOrNull() ?: return@mapNotNull null
            if (number < 1 || !path.startsWith(directory)) return@mapNotNull null
            NativeSite(path, number)
        }.distinctBy { it.file }.toList()
    }
}
