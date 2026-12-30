package org.hapanta.idea.analysis

import java.nio.file.Path

/** IntelliJ documents use LF and UTF-16 offsets. The CLI linter counts one column per Unicode scalar. */
internal class SourceText(val text: String) {
    private val starts = buildList {
        add(0)
        text.forEachIndexed { index, c -> if (c == '\n') add(index + 1) }
    }.toIntArray()

    fun lineStart(line: Int): Int = starts[line]
    fun lineEnd(line: Int): Int = starts.getOrNull(line + 1)?.minus(1) ?: text.length

    fun at(line: Int, column: Int, width: Int, utf16: Boolean): Span? {
        if (line !in starts.indices || column < 0 || width < 0) return null
        val start = lineStart(line)
        val end = lineEnd(line)
        if (utf16) {
            if (column > end - start || width > end - start - column) return null
            return Span(start + column, start + column + width)
        }
        val count = text.codePointCount(start, end)
        if (column > count) return null
        val from = text.offsetByCodePoints(start, column)
        return Span(from, text.offsetByCodePoints(from, width.coerceAtMost(count - column)))
    }
}

internal data class Span(val start: Int, val end: Int)
internal data class Finding(val span: Span, val line: Int, val code: String, val message: String, val error: Boolean)
internal data class FormHint(val offset: Int, val form: String)
internal data class SourceAnalysis(
    val hints: List<FormHint> = emptyList(),
    val parameters: Set<Span> = emptySet(),
    val findings: List<Finding> = emptyList(),
    val dependencies: Set<Path> = emptySet(),
)
