package org.hapanta.idea.analysis

import org.hapanta.idea.language.HapantaScanner
import org.hapanta.idea.language.TokenKind

internal data class SourceEdit(
    val title: String,
    val span: Span,
    val replacement: String,
    val caret: Int? = null,
)

internal object SourceEdits {
    /** Restrict destructive fixes to the exact kind and span checked by the compiler. */
    fun forFinding(source: SourceText, finding: Finding, parameters: Set<Span>): List<SourceEdit> = buildList {
        val span = finding.span
        val from = source.lineStart(finding.line)
        val end = source.lineEnd(finding.line)
        val code = source.text.substring(span.start, span.end)
        when (finding.code) {
            "H101" -> if (span in parameters) add(SourceEdit("Ignore this parameter with _", span, "_"))
            "H104" -> add(SourceEdit("Document this declaration", Span(from, from), "⍝ \n", from + 2))
            "H201" -> if (code.all { it == ' ' || it == '\t' }) add(SourceEdit("Remove trailing whitespace", span, ""))
            "H202" -> if (code == "\t") add(SourceEdit("Replace the tab with spaces", span, "    "))
            "H203" -> if (!source.text.endsWith('\n')) add(SourceEdit("Add final line feed", Span(end, end), "\n"))
            "H204" -> if (from == end && end < source.text.length) {
                add(SourceEdit("Remove extra blank line", Span(from, end + 1), ""))
            }

            "H205" -> add(SourceEdit("Remove direction control", span, ""))
        }
        if (!finding.error && finding.code.matches(Regex("H10[1-6]"))) {
            suppression(source.text, from, end, finding.code)?.let(::add)
        }
    }

    private fun suppression(text: String, start: Int, end: Int, code: String): SourceEdit? {
        val scanner = HapantaScanner(text, start, end)
        while (true) {
            when (scanner.next()) {
                TokenKind.COMMENT -> {
                    val body = text.substring(scanner.start, end)
                    val directive = Regex("""^⍝\s*lint:ignore\s+([A-Z0-9,]+)""").find(body)
                    if (directive != null) {
                        if (code in directive.groupValues[1].split(',')) return null
                        val pos = scanner.start + directive.value.length
                        return SourceEdit("Suppress $code on this line", Span(pos, pos), ",$code")
                    }
                    val pos = scanner.start + 1
                    return SourceEdit("Suppress $code on this line", Span(pos, pos), " lint:ignore $code ")
                }

                null -> return SourceEdit("Suppress $code on this line", Span(end, end), " ⍝ lint:ignore $code")
                else -> Unit
            }
        }
    }
}
