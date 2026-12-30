package org.hapanta.idea.glyphs

import org.hapanta.idea.language.LanguageFacts
import org.hapanta.idea.language.TokenKind

internal data class Glyph(
    val spelling: String,
    val name: String,
    val category: String,
    val description: String,
    val example: String,
    val unicode: String,
    val keys: List<String>,
) {
    val shortcuts = keys.joinToString("  ") { "`$it" }
    val paired = spelling.length == 2 && LanguageFacts.pairs[spelling[0]] == spelling[1]
    val searchable = listOf(name, category, description, unicode, example).joinToString(" ").lowercase()

    fun insertion(selection: String?) = if (paired) {
        spelling.first() + selection.orEmpty() + spelling.last()
    } else spelling
}

internal object GlyphCatalog {
    const val LEADER = '`'

    val entries: List<Glyph> = checkNotNull(javaClass.getResourceAsStream("/glyphs.tsv"))
        .bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.map { line ->
                val row = line.split('\t')
                Glyph(row[0], row[1], row[2], row[3], row[4], row[5], row.drop(6))
            }.toList()
        }

    private val byKey = entries.flatMap { entry -> entry.keys.map { it to entry } }.toMap()
    private val bySpelling = buildMap<String, Glyph> {
        for (glyph in GlyphCatalog.entries) {
            put(glyph.spelling, glyph)
            if (glyph.paired) glyph.spelling.forEach { put(it.toString(), glyph) }
        }
    }

    fun shortcut(key: Char): Glyph? = byKey[key.toString()]

    fun search(query: String): List<Glyph> {
        val text = query.trim()
        if (text.isEmpty()) return entries
        if (text.length == 2 && text[0] == LEADER) return listOfNotNull(shortcut(text[1]))
        val words = text.lowercase().split(Regex("\\s+"))
        return entries.filter { it == bySpelling[text] || words.all(it.searchable::contains) }
            .sortedBy { entry ->
                when {
                    entry == bySpelling[text] -> 0
                    entry.name.startsWith(text, ignoreCase = true) -> 1
                    else -> 2
                }
            }
    }

    /** Only an actual glyph at this offset may mask the language server's name hover. */
    fun atToken(kind: TokenKind, text: String, offset: Int): Glyph? {
        if (offset !in text.indices) return null
        val spelling = when (kind) {
            TokenKind.COMMENT -> if (offset == 0) "⍝" else null
            TokenKind.STRING -> {
                val start = if (text.startsWith("b\"")) 1 else 0
                val quote = text[start]
                if (offset == start || offset == text.lastIndex && text[offset] == quote) quote.toString() else null
            }

            TokenKind.NUMBER -> if (offset == 0 && text.startsWith("¯")) "¯" else null
            TokenKind.VERB -> if (offset == 0 && text.startsWith("∆")) "∆" else null
            else -> text
        }
        return bySpelling[spelling]
    }
}
