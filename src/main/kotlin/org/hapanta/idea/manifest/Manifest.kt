package org.hapanta.idea.manifest

import org.hapanta.idea.language.HapantaScanner
import org.hapanta.idea.language.TokenKind

/** Offsets and literal values for editor assistance. The compiler remains the validator. */
internal data class Literal(val text: String, val start: Int, val end: Int, val closed: Boolean)

internal class Entry(val key: String, val start: Int, val colon: Int, var end: Int) {
    val values = mutableListOf<Literal>()

    fun literalAt(offset: Int) = values.firstOrNull {
        offset in it.start until it.end || !it.closed && offset == it.end
    }
}

internal class ManifestRecord(val section: String, val start: Int, var end: Int) {
    val entries = mutableListOf<Entry>()
    fun entry(key: String) = entries.firstOrNull { it.key == key }
    fun value(key: String) = entry(key)?.values?.firstOrNull()?.text
    fun entryAt(offset: Int) = entries.lastOrNull { offset in it.start..it.end }

    fun remaining(offset: Int): List<Field> {
        val occupied = entries.filterNot { offset in it.start..it.colon }.mapTo(hashSetOf()) { it.key }
        return ManifestSchema.fields(this).filterNot { it.name in occupied }
    }
}

internal class Manifest private constructor(
    private val records: List<ManifestRecord>,
    private val comments: List<IntRange>,
) {
    val root get() = records.firstOrNull()

    fun recordAt(offset: Int) = if (comments.any { offset in it }) null
    else records.lastOrNull { offset > it.start && offset <= it.end }

    fun records(section: String) = records.filter { it.section == section }

    fun values(section: String, field: String): List<Literal> =
        records(section).flatMap { it.entry(field)?.values.orEmpty() }

    fun choices(record: ManifestRecord, entry: Entry): List<String> {
        val defined = when (record.section to entry.key) {
            "tasks" to "profile" -> values("profiles", "name").map { it.text }
            "tasks" to "depends" -> listOf("check", "test", "build", "verify") +
                    values("tasks", "name").map { it.text }.filterNot { it == record.value("name") }

            "development" to "member" -> values("workspace.hap", "members").map { it.text }
            else -> emptyList()
        }
        val choices = ManifestSchema.field(record.section, entry.key)?.choices.orEmpty()
        return (choices + defined).distinct().filter { it.isNotBlank() }
    }

    companion object {
        /** Recover incomplete records at EOF so completion also works as the user types. */
        fun parse(fileName: String, source: CharSequence): Manifest {
            val records = mutableListOf<ManifestRecord>()
            val stack = ArrayDeque<ManifestRecord>()
            val comments = mutableListOf<IntRange>()
            val lexer = HapantaScanner(source)
            var wordStart = 0
            var word = ""
            while (true) {
                val kind = lexer.next() ?: break
                val start = lexer.start
                val record = stack.lastOrNull()
                val current = record?.entries?.lastOrNull()?.takeIf { it.end == source.length }
                when (kind) {
                    TokenKind.SPACE -> continue
                    TokenKind.COMMENT -> {
                        comments.add(start..lexer.end)
                        continue
                    }

                    TokenKind.DELIMITER -> when (source[start]) {
                        '⟨' -> {
                            val section = if (record == null) fileName else current?.key.orEmpty()
                            val nested = ManifestRecord(section, start, source.length)
                            stack.addLast(nested)
                            records.add(nested)
                        }

                        '⟩' -> {
                            current?.end = start
                            stack.removeLastOrNull()?.end = start
                        }
                    }

                    TokenKind.SEPARATOR -> when (source[start]) {
                        ',' -> current?.end = start
                        ':' -> if (word.isNotEmpty()) record?.entries?.add(Entry(word, wordStart, start, source.length))
                    }

                    TokenKind.STRING -> if (current != null && source[start] == '"') {
                        val closed = lexer.end > start + 1 && source[lexer.end - 1] == '"'
                        val text = source.subSequence(start + 1, if (closed) lexer.end - 1 else lexer.end).toString()
                        current.values.add(Literal(text, start, lexer.end, closed))
                    }

                    TokenKind.NAME, TokenKind.VERB, TokenKind.FIELD, TokenKind.FORM, TokenKind.CONSTANT -> {
                        wordStart = start
                        word = source.subSequence(start, lexer.end).toString()
                        continue
                    }

                    else -> Unit
                }
                word = ""
            }
            return Manifest(records, comments)
        }
    }
}
