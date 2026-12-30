package org.hapanta.idea.formatting

import com.intellij.application.options.CodeStyle
import com.intellij.lang.Language
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.Project
import com.intellij.psi.codeStyle.lineIndent.LineIndentProvider
import org.hapanta.idea.language.HapantaLanguage
import org.hapanta.idea.language.HapantaScanner
import org.hapanta.idea.language.LanguageFacts
import org.hapanta.idea.language.TokenKind

internal class HapantaIndent : LineIndentProvider {
    override fun isSuitableFor(language: Language?) = language === HapantaLanguage

    override fun getLineIndent(project: Project, editor: Editor, language: Language?, offset: Int): String? {
        if (!isSuitableFor(language)) return null
        val document = editor.document
        val line = document.getLineNumber(offset)
        if (line == 0) return ""
        val text = document.charsSequence
        val previous = text.subSequence(document.getLineStartOffset(line - 1), document.getLineEndOffset(line - 1))
        val current = text.subSequence(document.getLineStartOffset(line), document.getLineEndOffset(line))
        val size = CodeStyle.getIndentOptions(project, document).INDENT_SIZE
        return indentation(previous, current, size)
    }

    companion object {
        fun indentation(previous: CharSequence, current: CharSequence, size: Int): String {
            val scanner = HapantaScanner(previous)
            var last: Char? = null
            var open = 0
            while (true) {
                when (scanner.next()) {
                    null, TokenKind.COMMENT -> break
                    TokenKind.SPACE -> continue
                    TokenKind.STRING -> {
                        last = null
                        continue
                    }

                    TokenKind.DELIMITER -> open += if (previous[scanner.start] in LanguageFacts.pairs) 1 else -1
                    else -> Unit
                }
                last = previous[scanner.end - 1]
            }
            val level = previous.takeWhile { it == ' ' || it == '\t' }.sumOf { if (it == '\t') size else 1 }
            val beginsBody = last == '←' || last == '⇐' || last == '⊨'
            val closing = current.trimStart().firstOrNull() in LanguageFacts.pairs.values
            val extra = if (open > 0 || beginsBody) size else 0
            return " ".repeat((level + extra - if (closing) size else 0).coerceAtLeast(0))
        }
    }
}
