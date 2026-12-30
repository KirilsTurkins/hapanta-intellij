package org.hapanta.idea.editor

import com.intellij.codeInsight.editorActions.SimpleTokenSetQuoteHandler
import com.intellij.lang.BracePair
import com.intellij.lang.PairedBraceMatcher
import com.intellij.psi.PsiFile
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType
import org.hapanta.idea.language.LanguageFacts
import org.hapanta.idea.language.TokenKind
import org.hapanta.idea.language.Tokens

internal class HapantaQuotes : SimpleTokenSetQuoteHandler(Tokens.string)

internal class HapantaPairs : PairedBraceMatcher {
    private val pairs = LanguageFacts.pairs.map { (left, right) ->
        BracePair(Tokens.delimiters.getValue(left), Tokens.delimiters.getValue(right), left in "{⟨")
    }.toTypedArray()
    private val followers = pairs.map { it.rightBraceType }.toSet() + setOf(
        Tokens.comment, Tokens.kinds.getValue(TokenKind.SEPARATOR), Tokens.kinds.getValue(TokenKind.DOT),
    )

    override fun getPairs() = pairs
    override fun getCodeConstructStart(file: PsiFile, openingBraceOffset: Int) = openingBraceOffset
    override fun isPairedBracesAllowedBeforeType(left: IElementType, next: IElementType?) =
        next == null || next == TokenType.WHITE_SPACE || next in followers
}
