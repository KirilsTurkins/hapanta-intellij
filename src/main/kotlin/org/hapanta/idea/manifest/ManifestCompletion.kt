package org.hapanta.idea.manifest

import com.intellij.codeInsight.completion.CompletionContributor
import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.codeInsight.completion.InsertionContext
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.icons.AllIcons
import com.intellij.openapi.project.DumbAware
import org.hapanta.idea.language.HapantaScanner
import org.hapanta.idea.language.TokenKind

internal class ManifestCompletion : CompletionContributor(), DumbAware {
    override fun fillCompletionVariants(parameters: CompletionParameters, result: CompletionResultSet) {
        val file = parameters.originalFile
        val manifest = file.manifest() ?: return
        val offset = parameters.offset
        val record = manifest.recordAt(offset) ?: return
        val entry = record.entryAt(offset)
        // Source-level verb and glyph completions are not valid in literal metadata.
        result.stopHere()
        if (entry == null || offset <= entry.colon) {
            for (field in record.remaining(offset)) {
                result.addElement(
                    LookupElementBuilder.create(field.name)
                        .withIcon(AllIcons.Nodes.Field)
                        .withTailText("  ${field.help}", true)
                        .withInsertHandler { context, _ -> insertField(context, field) })
            }
            return
        }

        val literal = entry.literalAt(offset)
        val local = if (ManifestNames.namesPackages(record.section, entry.key)) {
            ManifestNames.candidates(file, record.section)
        } else {
            file.virtualFile?.parent?.let { ManifestFiles.candidates(it, record.section, entry.key) }.orEmpty()
        }
        val occupied = entry.values.filterNot { it == literal }.mapTo(hashSetOf()) { it.text }
        val choices = (manifest.choices(record, entry) + local).distinct().filter { choice ->
            choice !in occupied && choice.none { it.isISOControl() || it == '"' || it == '\\' }
        }
        val prefix = if (literal == null) result else {
            val typed = (offset - literal.start - 1).coerceAtLeast(0)
            result.withPrefixMatcher(literal.text.take(typed))
        }
        for (choice in choices) {
            prefix.addElement(
                LookupElementBuilder.create(choice)
                    .withIcon(AllIcons.Nodes.Constant)
                    .withInsertHandler { context, _ -> insertValue(context, literal) })
        }
    }

    private fun insertValue(context: InsertionContext, literal: Literal?) {
        val document = context.document
        val tail = context.tailOffset
        if (context.completionChar == '"') context.setAddCompletionChar(false)
        if (literal == null || context.startOffset <= literal.start) {
            document.insertString(tail, "\"")
            document.insertString(context.startOffset, "\"")
            context.editor.caretModel.moveToOffset(tail + 2)
            return
        }
        // Tab can already have replaced part of the suffix. Re-lex the current
        // literal instead of deleting a length calculated before the insertion.
        val chars = document.charsSequence
        val lexer = HapantaScanner(chars, literal.start)
        if (lexer.next() != TokenKind.STRING || lexer.end < tail) return
        val closed = lexer.end > tail && chars[lexer.end - 1] == '"'
        if (closed) {
            document.deleteString(tail, lexer.end - 1)
        } else {
            document.insertString(tail, "\"")
        }
        context.editor.caretModel.moveToOffset(tail + 1)
    }

    private fun insertField(context: InsertionContext, field: Field) {
        val document = context.document
        val tail = context.tailOffset
        val chars = document.charsSequence
        var end = tail
        while (end < chars.length && chars[end].isLetterOrDigit()) end++
        var next = end
        while (next < chars.length && chars[next].isWhitespace()) next++
        val hasColon = next < chars.length && chars[next] == ':'
        if (end > tail) document.deleteString(tail, end)
        if (context.completionChar == ':') context.setAddCompletionChar(false)
        if (hasColon) return
        document.insertString(tail, ": " + field.template)
        val inside = tail + 2 + if (field.template == "[⟨⟩]") 2 else 1
        context.editor.caretModel.moveToOffset(inside)
        if (field.template.startsWith('"') && field.template.length > 2) {
            context.editor.selectionModel.setSelection(inside, inside + field.template.length - 2)
        }
    }
}
