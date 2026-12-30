package org.hapanta.idea.library

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.psi.PsiFile
import org.hapanta.idea.language.HapantaToken
import org.hapanta.idea.language.TokenKind
import org.hapanta.idea.language.nameAtCaret
import org.hapanta.idea.toolwindow.ShowHapantaWindow

/** Use the selected path segment, just as hover distinguishes std.ui from std.ui.Run. */
internal class ShowInLibrary : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(event: AnActionEvent) {
        event.presentation.isEnabledAndVisible = selectedName(event) != null
    }

    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        val name = selectedName(event) ?: return
        ShowHapantaWindow.library(project, name)
    }

    private fun selectedName(event: AnActionEvent): String? {
        val editor = event.getData(CommonDataKeys.EDITOR) ?: return null
        val file = event.getData(CommonDataKeys.PSI_FILE) ?: return null
        return standardName(file, editor)
    }

    internal fun standardName(file: PsiFile, editor: Editor): String? {
        val end = file.nameAtCaret(editor) ?: return null
        var token = end
        while (token.prevSibling?.textMatches(".") == true) {
            val part = token.prevSibling.prevSibling ?: return null
            if ((part.node.elementType as? HapantaToken)?.kind != TokenKind.NAME) return null
            token = part
        }
        if (token === end || !token.textMatches("std")) return null
        return editor.document.charsSequence.subSequence(token.textOffset, end.textRange.endOffset).toString()
    }
}
