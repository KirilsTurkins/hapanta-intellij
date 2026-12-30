package org.hapanta.idea.editor

import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.Annotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.editor.HighlighterColors
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.fileTypes.SyntaxHighlighter
import com.intellij.openapi.fileTypes.SyntaxHighlighterBase
import com.intellij.openapi.fileTypes.SyntaxHighlighterFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.tree.IElementType
import org.hapanta.idea.language.HapantaGroup
import org.hapanta.idea.language.HapantaLexer
import org.hapanta.idea.language.HapantaToken
import org.hapanta.idea.language.TokenKind
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors as Defaults

internal class HapantaHighlighter : SyntaxHighlighterFactory() {
    override fun getSyntaxHighlighter(project: Project?, file: VirtualFile?): SyntaxHighlighter = Highlighter

    private object Highlighter : SyntaxHighlighterBase() {
        override fun getHighlightingLexer() = HapantaLexer()

        override fun getTokenHighlights(type: IElementType): Array<TextAttributesKey> =
            pack(
                when ((type as? HapantaToken)?.kind) {
                    TokenKind.COMMENT -> Defaults.LINE_COMMENT
                    TokenKind.STRING -> Defaults.STRING
                    TokenKind.NUMBER -> Defaults.NUMBER
                    TokenKind.FORM -> HapantaColors.form
                    TokenKind.FIELD -> HapantaColors.field
                    TokenKind.ARGUMENT -> HapantaColors.parameter
                    TokenKind.EXTENT -> Defaults.PREDEFINED_SYMBOL
                    TokenKind.SEPARATOR -> Defaults.COMMA
                    TokenKind.DOT -> Defaults.DOT
                    TokenKind.CONSTANT -> Defaults.CONSTANT
                    TokenKind.CONTROL -> HapantaColors.control
                    TokenKind.NAME -> HapantaColors.value
                    TokenKind.VERB -> HapantaColors.call
                    TokenKind.OPERATOR -> HapantaColors.operator
                    TokenKind.DELIMITER -> HapantaColors.nesting.first()
                    TokenKind.INVALID -> HighlighterColors.BAD_CHARACTER
                    TokenKind.SPACE, null -> null
                }
            )
    }
}

internal class BracketColors : Annotator {
    override fun annotate(element: PsiElement, holder: AnnotationHolder) {
        if (element !is HapantaGroup) return
        val depth = generateSequence(element.parent) { it.parent }.takeWhile { it is HapantaGroup }.count()
        val level = depth % HapantaColors.nesting.size
        if (level == 0) return
        for (brace in listOf(element.firstChild, element.lastChild)) {
            holder.newSilentAnnotation(HighlightSeverity.INFORMATION)
                .range(brace).textAttributes(HapantaColors.nesting[level]).create()
        }
    }
}
