package org.hapanta.idea.language

/** Source spelling of one-line text values, including doubled quotes and backslash escapes. */
internal object TextLiteral {
    fun encode(text: String): String = buildString {
        append('"')
        for (c in text) append(
            when (c) {
                '"' -> "\"\""
                '\\' -> "\\\\"
                '\n' -> "\\n"
                '\t' -> "\\t"
                '\r' -> "\\r"
                else -> c.toString()
            }
        )
        append('"')
    }

    fun decode(literal: String): String? {
        if (literal.length < 2 || literal.first() != '"' || literal.last() != '"') return null
        return buildString {
            var index = 1
            while (index < literal.lastIndex) {
                val c = literal[index++]
                when (c) {
                    '"' -> {
                        if (index >= literal.lastIndex || literal[index++] != '"') return null
                        append('"')
                    }

                    '\\' -> {
                        if (index >= literal.lastIndex) return null
                        append(
                            when (val escaped = literal[index++]) {
                                't' -> '\t'
                                'n' -> '\n'
                                'r' -> '\r'
                                '"', '\'', '\\' -> escaped
                                else -> return null
                            }
                        )
                    }

                    '\n', '\r' -> return null
                    else -> append(c)
                }
            }
        }
    }
}
