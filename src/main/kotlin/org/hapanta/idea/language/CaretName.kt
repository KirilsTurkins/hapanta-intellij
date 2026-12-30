package org.hapanta.idea.language

import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile

/** Accept a caret inside a name or immediately after it, including at the end of the document. */
internal fun PsiFile.nameAtCaret(editor: Editor): PsiElement? {
    if (editor.caretModel.caretCount != 1 || !virtualFile.isProgramSource()) return null
    val offset = editor.caretModel.offset
    fun nameAt(position: Int) = findElementAt(position)?.takeIf {
        val kind = (it.node.elementType as? HapantaToken)?.kind
        kind == TokenKind.NAME || kind == TokenKind.VERB
    }
    return nameAt(offset) ?: if (offset > 0) nameAt(offset - 1) else null
}
