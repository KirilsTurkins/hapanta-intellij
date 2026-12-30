package org.hapanta.idea.language

import com.intellij.lexer.LexerBase
import com.intellij.psi.TokenType
import com.intellij.psi.tree.IElementType

internal class HapantaToken(val kind: TokenKind, name: String = kind.name) : IElementType(name, HapantaLanguage)

internal object Tokens {
    val kinds = TokenKind.entries.associateWith {
        if (it == TokenKind.SPACE) TokenType.WHITE_SPACE else HapantaToken(it)
    }
    val delimiters = (LanguageFacts.pairs.keys + LanguageFacts.pairs.values).associateWith {
        HapantaToken(TokenKind.DELIMITER, it.toString())
    }
    val comment = kinds.getValue(TokenKind.COMMENT)
    val string = kinds.getValue(TokenKind.STRING)
}

internal class HapantaLexer : LexerBase() {
    private var source: CharSequence = ""
    private var limit = 0
    private var scanner = HapantaScanner("")
    private var token: IElementType? = null

    override fun start(buffer: CharSequence, startOffset: Int, endOffset: Int, initialState: Int) {
        source = buffer
        limit = endOffset
        scanner = HapantaScanner(buffer, startOffset, endOffset)
        advance()
    }

    override fun advance() {
        token = when (val kind = scanner.next()) {
            null -> null
            TokenKind.DELIMITER -> Tokens.delimiters.getValue(source[scanner.start])
            else -> Tokens.kinds.getValue(kind)
        }
    }

    override fun getState() = 0
    override fun getTokenType() = token
    override fun getTokenStart() = scanner.start
    override fun getTokenEnd() = scanner.end
    override fun getBufferSequence() = source
    override fun getBufferEnd() = limit
}
