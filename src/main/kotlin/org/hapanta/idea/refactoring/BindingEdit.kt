package org.hapanta.idea.refactoring

import org.hapanta.idea.analysis.SourceBindings
import org.hapanta.idea.analysis.Span
import org.hapanta.idea.language.HapantaScanner
import org.hapanta.idea.language.TokenKind

/** A single document's part of a rename. Validate every declaration and reference, including other names. */
internal class BindingEdit private constructor(
    private val before: SourceBindings,
    private val key: String,
    val oldName: String,
    val name: String,
    val occurrences: List<Span>,
    val preview: String,
    val definitions: Int,
) {
    fun verify(after: SourceBindings) {
        val message = "This name would change how another name resolves. Choose a different name."
        require(before.declarations.size == after.declarations.size) { message }
        require(before.references.size == after.references.size) { message }
        // The compiler includes declaration columns in its binding IDs. Compare the updated
        // IDs at corresponding declaration sites, including declarations shifted on the same line.
        val keys = mutableMapOf<String, String>()
        for ((original, edited) in before.declarations.zip(after.declarations)) {
            val expectedName = if (original.key == key) name else original.name
            val expected = original.copy(span = moved(original.span), name = expectedName, key = edited.key)
            require(edited == expected) { message }
            val previous = keys.put(original.key, edited.key)
            require(previous == null || previous == edited.key) { message }
        }
        require(keys.values.distinct().size == keys.size) { message }
        for ((original, edited) in before.references.zip(after.references)) {
            val target = keys[original.key] ?: original.key
            require(edited == original.copy(span = moved(original.span), key = target)) { message }
        }
    }

    private fun moved(span: Span): Span {
        val index = occurrences.binarySearchBy(span.start) { it.start }
        val count = if (index >= 0) index else -index - 1
        val delta = name.length - oldName.length
        val start = span.start + count * delta
        val end = if (index >= 0 && span == occurrences[index]) start + name.length else span.end + count * delta
        return Span(start, end)
    }

    companion object {
        fun spellingError(oldName: String, name: String): String? {
            val kind = nameKind(oldName)
            return when {
                kind == null || kind != nameKind(name) -> "Use a single Hapanta name of the same kind."
                oldName == "Main" || name == "Main" -> "Main is reserved for the application entry point."
                oldName == name -> "Enter a different name."
                else -> null
            }
        }

        private fun nameKind(name: String): TokenKind? {
            val lexer = HapantaScanner(name)
            val kind = lexer.next()
            return kind?.takeIf { lexer.end == name.length && (it == TokenKind.NAME || it == TokenKind.VERB) }
        }

        fun prepare(
            text: String,
            bindings: SourceBindings,
            key: String,
            oldName: String,
            name: String,
            definesBinding: Boolean,
        ): BindingEdit {
            require(key.isNotBlank()) { "Select a name that the compiler can resolve." }
            spellingError(oldName, name)?.let { throw IllegalArgumentException(it) }
            val symbols = bindings.declarations.filter { it.key == key }
            require(symbols.isNotEmpty() == definesBinding) { "Cannot locate the expected declaration." }
            require(symbols.all { it.name == oldName && it.role in setOf("parameter", "value", "equation") }) {
                "Only parameters, values and equations can be renamed."
            }
            val uses = bindings.references.filter { it.key == key }
            require(uses.isNotEmpty() && uses.filter { it.declaration }.map { it.span } == symbols.map { it.span }) {
                "The declaration or one of its references changed."
            }
            val spans = uses.map { it.span }
            val preview = buildString {
                var last = 0
                for (span in spans) {
                    require(last <= span.start && text.substring(span.start, span.end) == oldName) {
                        "A reference does not match the declaration spelling."
                    }
                    append(text, last, span.start)
                    append(name)
                    last = span.end
                }
                append(text, last, text.length)
            }
            return BindingEdit(bindings, key, oldName, name, spans, preview, symbols.size)
        }
    }
}
