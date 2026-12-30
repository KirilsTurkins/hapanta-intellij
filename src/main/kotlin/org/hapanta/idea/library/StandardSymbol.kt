package org.hapanta.idea.library

import java.nio.file.Path

/** One row of the installed compiler's standard catalog. Source positions are one-based. */
internal data class StandardSymbol(
    val qualifiedName: String,
    val owner: String,
    val edition: String,
    val role: String,
    val effect: String,
    val implementation: String,
    override val file: Path,
    override val line: Int,
    val signature: String = "",
    val documentation: String = "",
) : LibraryItem {
    val member = qualifiedName.substringAfterLast('.')
    val module = qualifiedName.substringBeforeLast('.')
    override val title get() = member
    override val subtitle get() = module
    override val searchable =
        "$qualifiedName $owner $role $effect $implementation $signature $documentation".lowercase()

    override fun rank(query: String): Int = when {
        qualifiedName.equals(query, true) || member.equals(query, true) -> 0
        member.startsWith(query, true) -> 1
        qualifiedName.contains(query, true) -> 2
        else -> 3
    }

    fun withDocumentation(lines: List<String>): StandardSymbol {
        val declaration = lines.getOrNull(line - 1) ?: return this
        val heading = declaration.substringBefore('⇐').trim()
        val notes = (line - 2 downTo 0).asSequence().map { lines[it].trimStart() }
            .takeWhile { it.startsWith("⍝") }
            .map { it.drop(1).trim() }
            .toList().asReversed().joinToString(" ")
        return copy(signature = heading, documentation = notes)
    }

    companion object {
        private val separator = Regex("""\s{2,}""")

        fun parse(root: Path, text: String): List<StandardSymbol> =
            text.lineSequence().filter(String::isNotBlank).mapNotNull { row ->
                val data = row.trim().split(separator, limit = 7)
                if (data.size != 7 || !data[0].startsWith("std.")) return@mapNotNull null
                val path = root.resolve(data[6].substringBeforeLast(':')).normalize()
                val line = data[6].substringAfterLast(':').toIntOrNull() ?: return@mapNotNull null
                if (!path.startsWith(root) || line < 1) return@mapNotNull null
                StandardSymbol(data[0], data[1], data[2], data[3], data[4], data[5], path, line)
            }.toList()
    }
}
