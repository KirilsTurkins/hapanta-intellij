package org.hapanta.idea.language

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class TextLiteralTest {
    @Test
    fun roundTripTitlesWithoutInjectingSourceOrNewlines() {
        for (text in listOf("", "a", "\"", "a \"quote\" and a \\ slash", "𠀀\n⍝\t\r", "\" ⊨ 0 = 0")) {
            val encoded = TextLiteral.encode(text)
            val lexer = HapantaScanner(encoded)
            assertEquals(TokenKind.STRING, lexer.next())
            assertEquals(encoded.length, lexer.end)
            assertEquals(text, TextLiteral.decode(encoded))
        }
        assertEquals("quoted \"here\"", TextLiteral.decode("\"quoted \\\"here\\\"\""))
        for (invalid in listOf("\"bad\\q\"", "\"\"\"", "\"⍝\" ⊨ \"test\"", "\"bad\nline\"")) {
            assertNull(TextLiteral.decode(invalid))
        }
    }
}
