package org.hapanta.idea.refactoring

import com.intellij.ide.TitledHandler
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.InputValidatorEx
import com.intellij.openapi.ui.Messages
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.refactoring.rename.RenameHandler
import org.hapanta.idea.analysis.Span
import org.hapanta.idea.language.nameAtCaret
import org.hapanta.idea.toolchain.HapantaToolchain

internal class HapantaRename : DumbAwareAction(), RenameHandler, TitledHandler {
    override fun getActionTitle() = "Rename Hapanta Symbol"
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(event: AnActionEvent) {
        event.presentation.isEnabledAndVisible = isAvailableOnDataContext(event.dataContext)
    }

    override fun isAvailableOnDataContext(context: DataContext): Boolean {
        val file = CommonDataKeys.PSI_FILE.getData(context) ?: return false
        val editor = CommonDataKeys.EDITOR.getData(context) ?: return false
        return candidate(file, editor) != null
    }

    override fun actionPerformed(event: AnActionEvent) {
        invoke(event.project ?: return, PsiElement.EMPTY_ARRAY, event.dataContext)
    }

    override fun invoke(project: Project, elements: Array<out PsiElement>, context: DataContext) {
        val editor = CommonDataKeys.EDITOR.getData(context) ?: return
        val file = CommonDataKeys.PSI_FILE.getData(context) ?: return
        invoke(project, editor, file, context)
    }

    override fun invoke(project: Project, editor: Editor, file: PsiFile, context: DataContext) {
        val element = candidate(file, editor) ?: return
        val oldName = element.text
        val range = element.textRange
        val session = RenameSession(project, editor, file.virtualFile, Span(range.startOffset, range.endOffset))
        val validator = object : InputValidatorEx {
            override fun getErrorText(inputString: String) = BindingEdit.spellingError(oldName, inputString)
        }
        val name = Messages.showInputDialog(
            project, "New name for ‘$oldName’:", actionTitle, null, oldName, validator,
        ) ?: return

        object : Task.Backgroundable(project, "Checking Hapanta rename", true) {
            private lateinit var rename: RenamePlan

            override fun run(indicator: ProgressIndicator) {
                rename = session.check(name, indicator)
            }

            override fun onSuccess() {
                if (project.isDisposed || editor.isDisposed) return
                val preview = rename.shared || rename.definitions > 1
                if (preview && !RenamePreview(project, rename).showAndGet()) return
                if (!session.apply(rename)) {
                    Messages.showInfoMessage(
                        project, "The source changed while checking the rename. Try again.", actionTitle,
                    )
                }
            }

            override fun onThrowable(error: Throwable) {
                if (!project.isDisposed) {
                    Messages.showErrorDialog(
                        project, error.message ?: "Hapanta could not validate the proposed name.", actionTitle,
                    )
                }
            }
        }.queue()
    }

    private fun candidate(file: PsiFile, editor: Editor): PsiElement? {
        if (editor.isViewer || !file.isWritable || !HapantaToolchain.isTrusted(file.project)) return null
        return file.nameAtCaret(editor)
    }
}
