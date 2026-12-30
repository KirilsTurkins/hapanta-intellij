package org.hapanta.idea.language

import org.hapanta.idea.formatting.HapantaIndent
import org.hapanta.idea.glyphs.GlyphCatalog
import org.hapanta.idea.language.TokenKind.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ScannerTest {
    private fun scan(text: String): List<Pair<TokenKind, String>> {
        val scanner = HapantaScanner(text)
        val tokens = buildList {
            while (true) {
                val kind = scanner.next() ?: break
                assertTrue(scanner.end > scanner.start)
                add(kind to text.substring(scanner.start, scanner.end))
            }
        }
        assertEquals(text, tokens.joinToString("") { it.second })
        return tokens.filterNot { it.first == SPACE }
    }

    @Test
    fun namesFollowHapantaRangesAndRoles() {
        assertEquals(
            listOf(
                NAME to "width", VERB to "∆面積", NAME to "𠀀2", NAME to "Český", VERB to "Δ",
                FORM to "ℤ", NAME to "ab", OPERATOR to "×", NAME to "cd", ARGUMENT to "_", NUMBER to "2"
            ),
            scan("width ∆面積 𠀀2 Český Δ ℤ ab×cd_2"),
        )
        assertEquals(INVALID, scan("🚀").single().first)
        assertEquals(INVALID, scan("*").single().first)
    }

    @Test
    fun halfOfASupplementaryCharacterDoesNotOverrunASlice() {
        val scanner = HapantaScanner("a𠀀", limit = 2)
        assertEquals(NAME, scanner.next())
        assertEquals(INVALID, scanner.next())
        assertEquals(2, scanner.end)
        assertNull(scanner.next())
    }

    @Test
    fun numericBranchesAndOperatorBoundaries() {
        assertEquals(
            listOf("0xff32", "i8", "5r7", "f64", "¯0.25e¯3f32", "¯127i8", "1", ".", "x", "/₂"),
            scan("0xff32i8 5r7f64 ¯0.25e¯3f32 ¯127i8 1.x /₂").map { it.second },
        )
        assertEquals(listOf(NUMBER, OPERATOR, NUMBER), scan("0xF+3f64").map { it.first })
    }

    @Test
    fun commentsAndQuotesDoNotConsumeTheNextLine() {
        val tokens = scan("b\"🚀\" \"a\"\"b\" '⍝' \"x\\\"y\" ⍝ ⇐\n'bad\n⟨age: flag⟩")
        assertEquals(
            listOf(STRING, STRING, STRING, STRING, COMMENT, STRING, DELIMITER, FIELD, SEPARATOR, FORM, DELIMITER),
            tokens.map { it.first })
    }

    @Test
    fun everyGlyphHasADistinctReadingAndEveryNonAsciiGlyphHasInput() {
        val entries = GlyphCatalog.entries
        assertEquals(105, entries.size)
        assertEquals(entries.size, entries.map { it.spelling }.distinct().size)
        for (glyph in entries) {
            assertTrue(glyph.name.isNotBlank())
            assertEquals(glyph.spelling.map { "U+%04X".format(it.code) }.joinToString(" "), glyph.unicode)
            assertTrue(glyph.spelling.all { it.code < 128 } || glyph.keys.isNotEmpty())
            for (key in glyph.keys) {
                assertEquals(glyph, GlyphCatalog.shortcut(key.single()), key)
                assertEquals(glyph, GlyphCatalog.search("`$key").single())
            }
            val example = if (glyph.spelling == "¯") "¯1" else glyph.spelling
            assertTrue(scan(example).none { it.first == INVALID }, glyph.spelling)
        }
        assertEquals(INVALID, scan("¯").single().first)
        assertEquals("×", GlyphCatalog.search("multiply").first().spelling)
        assertEquals("∑", GlyphCatalog.search("U+2211").single().spelling)
        assertEquals("▦", GlyphCatalog.search("gpu").first().spelling)
    }

    @Test
    fun onlyGlyphBoundariesProvideDocumentation() {
        val bytes = "b\"🚀+\""
        assertNull(GlyphCatalog.atToken(STRING, bytes, 0))
        assertEquals("\"", GlyphCatalog.atToken(STRING, bytes, 1)?.spelling)
        assertNull(GlyphCatalog.atToken(STRING, bytes, 4))
        assertEquals("\"", GlyphCatalog.atToken(STRING, bytes, 5)?.spelling)
        assertNull(GlyphCatalog.atToken(COMMENT, "⍝ +", 2))
        assertNull(GlyphCatalog.atToken(NUMBER, "1.5", 1))
        assertEquals("/₂", GlyphCatalog.atToken(OPERATOR, "/₂", 1)?.spelling)
        assertEquals("⟨⟩", GlyphCatalog.atToken(DELIMITER, "⟩", 0)?.spelling)
    }

    @Test
    fun indentationUsesCodeOutsideCommentsAndStrings() {
        fun indent(previous: String, current: String = "") = HapantaIndent.indentation(previous, current, 4)
        assertEquals("    ", indent("Double x ⇐ ⍝ first case"))
        assertEquals("        ", indent("    \"one\" ⊨"))
        assertEquals("    ", indent("    name ← \"⟨\" ⍝ ["))
        assertEquals("", indent("    field: 1", "⟩"))
        assertEquals("    ", indent("⟨name: \"☀\","))
    }
}
