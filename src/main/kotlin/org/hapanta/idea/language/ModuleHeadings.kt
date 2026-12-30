package org.hapanta.idea.language

internal enum class HeadingKind { VALUE, VERB, TEST }

/** UTF-16 document offset and one-based source line of the declared name. */
internal data class Heading(val name: String, val offset: Int, val line: Int, val kind: HeadingKind)

/**
 * Read top-level statement heads using only file contents. A name inside a record pattern can itself
 * be a verb, so only consider verb tokens at depth zero. Laws and indented locals are not declarations
 * in the module's outline. Full resolution, including overload selection, belongs to the compiler.
 */
internal object ModuleHeadings {
    fun scan(source: CharSequence, visit: (Heading) -> Unit) {
        val lexer = HapantaScanner(source)
        var depth = 0
        var line = 1
        var start = 0
        var head: Head? = null
        while (true) {
            val kind = lexer.next() ?: break
            if (kind == TokenKind.SPACE) {
                for (i in lexer.start until lexer.end) {
                    if (source[i] != '\n') continue
                    line++
                    start = i + 1
                    if (depth == 0) head = null
                }
                continue
            }
            if (kind == TokenKind.COMMENT) continue
            val char = source[lexer.start]
            if (depth == 0) {
                if (lexer.start == start) head = Head()
                if (char in "←⇐⊨↞:") {
                    head?.finish(char)?.let(visit)
                    head = null
                } else {
                    head?.take(source, lexer, kind, line)
                }
            }
            if (kind == TokenKind.DELIMITER) {
                depth = if (char in LanguageFacts.pairs) depth + 1 else (depth - 1).coerceAtLeast(0)
            }
        }
    }

    private class Head {
        private var size = 0
        private var first: Heading? = null
        private var verb: Heading? = null

        fun take(text: CharSequence, token: HapantaScanner, kind: TokenKind, line: Int) {
            size++
            if (size != 1 && (kind != TokenKind.VERB || verb != null)) return
            val word = text.subSequence(token.start, token.end).toString()
            val name = when (kind) {
                TokenKind.NAME -> Heading(word, token.start, line, HeadingKind.VALUE)
                TokenKind.VERB -> Heading(word, token.start, line, HeadingKind.VERB).also { verb = it }
                TokenKind.STRING -> TextLiteral.decode(word)?.let { Heading(it, token.start, line, HeadingKind.TEST) }
                else -> null
            }
            if (size == 1) first = name
        }

        fun finish(mark: Char): Heading? = when (mark) {
            '⊨' -> first?.takeIf { size == 1 && it.kind == HeadingKind.TEST }
            '←', '⇐' -> verb ?: first?.takeIf { size == 1 && it.kind == HeadingKind.VALUE }
            else -> null
        }
    }
}
