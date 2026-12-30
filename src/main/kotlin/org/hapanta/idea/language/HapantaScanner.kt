package org.hapanta.idea.language

import java.util.regex.Pattern

internal enum class TokenKind {
    SPACE, COMMENT, STRING, NUMBER, FORM, CONSTANT, FIELD, ARGUMENT, EXTENT, SEPARATOR,
    DOT, NAME, VERB, OPERATOR, CONTROL, DELIMITER, INVALID,
}

/** A single pass over a UTF-16 slice. No token, including a literal, crosses a physical newline. */
internal class HapantaScanner(
    private val source: CharSequence,
    startOffset: Int = 0,
    private val limit: Int = source.length,
) {
    var start = startOffset
        private set
    var end = startOffset
        private set

    private fun codeAt(index: Int): Int =
        if (index + 1 == limit) source[index].code else Character.codePointAt(source, index)

    fun next(): TokenKind? {
        start = end
        if (start >= limit) return null
        val cp = codeAt(start)
        val first = source[start]
        end += Character.charCount(cp)
        return when {
            first in " \r\n\t" -> {
                while (end < limit && source[end] in " \r\n\t") end++
                TokenKind.SPACE
            }

            first == '⍝' -> {
                while (hasMoreOnLine()) end++
                TokenKind.COMMENT
            }

            first == '"' || first == '\'' || first == 'b' && end < limit && source[end] == '"' -> {
                readLiteral(if (first == 'b') source[end++] else first)
                TokenKind.STRING
            }

            first == '¯' || first in '0'..'9' -> {
                val match = number.matcher(source).region(start, limit)
                if (!match.lookingAt()) return TokenKind.INVALID
                end = match.end()
                TokenKind.NUMBER
            }

            first in LanguageFacts.pairs || first in LanguageFacts.pairs.values -> TokenKind.DELIMITER
            first in "⍺⍵_" -> TokenKind.ARGUMENT
            first == '·' -> TokenKind.EXTENT
            first == '.' -> TokenKind.DOT
            first in ",:⋄" -> TokenKind.SEPARATOR
            first in LanguageFacts.CONTROL -> TokenKind.CONTROL
            first in LanguageFacts.OPERATORS -> {
                if (first == '/' && end < limit && source[end] == '₂') end++
                TokenKind.OPERATOR
            }

            LanguageFacts.isNameStart(cp) -> readName(cp)
            else -> TokenKind.INVALID
        }
    }

    private fun hasMoreOnLine() = end < limit && source[end] !in "\r\n"

    private fun readLiteral(quote: Char) {
        while (hasMoreOnLine()) {
            when (source[end++]) {
                '\\' -> if (hasMoreOnLine()) end++
                quote -> if (end < limit && source[end] == quote) end++ else return
            }
        }
    }

    private fun readName(initial: Int): TokenKind {
        while (end < limit) {
            val cp = codeAt(end)
            if (!LanguageFacts.isNamePart(cp)) break
            end += Character.charCount(cp)
        }
        val word = source.subSequence(start, end).toString()
        return when {
            isFieldLabel() -> TokenKind.FIELD
            word in LanguageFacts.forms -> TokenKind.FORM
            word == "true" || word == "false" -> TokenKind.CONSTANT
            LanguageFacts.isVerbStart(initial) -> TokenKind.VERB
            else -> TokenKind.NAME
        }
    }

    private fun isFieldLabel(): Boolean {
        var after = end
        while (after < limit && source[after] in " \t") after++
        if (after >= limit || source[after] != ':') return false
        var before = start - 1
        while (before >= 0 && source[before].isWhitespace()) before--
        return before >= 0 && source[before] in "⟨[,"
    }

    private companion object {
        // Only decimals accept an exponent or a width suffix. Hex takes priority over f32 etc.
        val number: Pattern = Pattern.compile(
            "¯?(?:0x[0-9A-Fa-f]+|[0-9]+r[0-9]+|[0-9]+(?:\\.[0-9]+)?(?:e¯?[0-9]+)?(?:[iuf][0-9]+)?)",
        )
    }
}
