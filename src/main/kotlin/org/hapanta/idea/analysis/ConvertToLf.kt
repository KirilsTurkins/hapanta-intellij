package org.hapanta.idea.analysis

import com.intellij.codeInsight.intention.IntentionAction
import com.intellij.codeStyle.AbstractConvertLineSeparatorsAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiFile

/** H003 concerns the on-disk separator. IntelliJ documents already contain normalized LF characters. */
internal class ConvertToLf(private val stamp: Long) : IntentionAction, DumbAware {
    override fun getText() = "Convert Hapanta file to LF"
    override fun getFamilyName() = "Hapanta quick fixes"
    override fun startInWriteAction() = false

    override fun isAvailable(project: Project, editor: Editor?, file: PsiFile): Boolean {
        val document = file.viewProvider.document ?: return false
        return file.isPhysical && file.isWritable && document.modificationStamp == stamp &&
                !FileDocumentManager.getInstance().isDocumentUnsaved(document)
    }

    override fun invoke(project: Project, editor: Editor?, file: PsiFile) {
        if (isAvailable(project, editor, file)) {
            AbstractConvertLineSeparatorsAction.changeLineSeparators(project, file.virtualFile, "\n")
        }
    }
}
