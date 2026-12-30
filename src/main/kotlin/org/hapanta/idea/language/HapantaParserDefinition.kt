package org.hapanta.idea.language

import com.intellij.extapi.psi.ASTWrapperPsiElement
import com.intellij.extapi.psi.PsiFileBase
import com.intellij.lang.ASTNode
import com.intellij.lang.ParserDefinition
import com.intellij.lang.PsiBuilder
import com.intellij.lang.PsiParser
import com.intellij.openapi.project.Project
import com.intellij.psi.FileViewProvider
import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.IFileElementType
import com.intellij.psi.tree.TokenSet

internal class HapantaFile(provider: FileViewProvider) : PsiFileBase(provider, HapantaLanguage) {
    override fun getFileType() = HapantaFileType
}

internal class HapantaGroup(node: ASTNode) : ASTWrapperPsiElement(node)

internal class HapantaParserDefinition : ParserDefinition {
    override fun createLexer(project: Project?) = HapantaLexer()
    override fun getFileNodeType() = fileNode
    override fun getCommentTokens() = TokenSet.create(Tokens.comment)
    override fun getStringLiteralElements() = TokenSet.create(Tokens.string)
    override fun createElement(node: ASTNode) = HapantaGroup(node)
    override fun createFile(provider: FileViewProvider) = HapantaFile(provider)

    // Preserve balanced groups for editor selection and bracket colors even while the
    // user is typing. The compiler owns expression parsing and recovery diagnostics.
    override fun createParser(project: Project?) = PsiParser { root, builder ->
        val file = builder.mark()
        val groups = ArrayDeque<Pair<Char, PsiBuilder.Marker>>()
        while (!builder.eof()) {
            if ((builder.tokenType as? HapantaToken)?.kind != TokenKind.DELIMITER) {
                builder.advanceLexer()
                continue
            }
            val delimiter = builder.tokenText!!.single()
            val closing = LanguageFacts.pairs[delimiter]
            if (closing != null) {
                groups.addLast(closing to builder.mark())
                builder.advanceLexer()
            } else {
                builder.advanceLexer()
                if (groups.isNotEmpty()) {
                    val (expected, group) = groups.removeLast()
                    if (expected == delimiter) group.done(groupNode) else group.drop()
                }
            }
        }
        while (groups.isNotEmpty()) groups.removeLast().second.drop()
        file.done(root)
        builder.treeBuilt
    }

    private companion object {
        val fileNode = IFileElementType(HapantaLanguage)
        val groupNode = IElementType("GROUP", HapantaLanguage)
    }
}
