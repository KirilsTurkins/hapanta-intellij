package org.hapanta.idea.analysis

import com.intellij.codeInsight.intention.IntentionAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiFile

internal class ApplySourceEdit(private val edit: SourceEdit, private val stamp: Long) : IntentionAction, DumbAware {
    override fun getText() = edit.title
    override fun getFamilyName() = "Hapanta quick fixes"
    override fun startInWriteAction() = true

    override fun isAvailable(project: Project, editor: Editor?, file: PsiFile): Boolean {
        val document = file.viewProvider.document ?: return false
        return document.modificationStamp == stamp && document.isWritable && edit.span.end <= document.textLength
    }

    override fun invoke(project: Project, editor: Editor?, file: PsiFile) {
        if (!isAvailable(project, editor, file)) return
        val document = file.viewProvider.document ?: return
        document.replaceString(edit.span.start, edit.span.end, edit.replacement)
        edit.caret?.let { editor?.caretModel?.moveToOffset(it) }
    }
}
