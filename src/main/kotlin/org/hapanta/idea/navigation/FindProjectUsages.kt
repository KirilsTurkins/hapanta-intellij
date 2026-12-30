package org.hapanta.idea.navigation

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.usages.UsageViewManager
import com.intellij.usages.UsageViewPresentation
import org.hapanta.idea.analysis.Span
import org.hapanta.idea.language.nameAtCaret
import org.hapanta.idea.toolchain.HapantaToolchain

internal class FindProjectUsages : AnAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(event: AnActionEvent) {
        val editor = event.getData(CommonDataKeys.EDITOR)
        val file = event.getData(CommonDataKeys.PSI_FILE)
        event.presentation.isEnabledAndVisible = editor != null && file?.nameAtCaret(editor) != null &&
                HapantaToolchain.isTrusted(file.project)
    }

    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        val editor = event.getData(CommonDataKeys.EDITOR) ?: return
        val file = event.getData(CommonDataKeys.PSI_FILE) ?: return
        val name = file.nameAtCaret(editor)?.textRange ?: return
        val span = Span(name.startOffset, name.endOffset)
        val search = ProjectUsageSearch(project, file.virtualFile, editor.document, span)
        object : Task.Backgroundable(project, "Finding Hapanta usages of ${search.name}", true) {
            private lateinit var result: SearchResult

            override fun run(indicator: ProgressIndicator) {
                result = search.run(indicator)
            }

            override fun onSuccess() {
                if (!project.isDisposed) show(project, search.name, result)
            }

            override fun onThrowable(error: Throwable) {
                if (!project.isDisposed) {
                    Messages.showErrorDialog(
                        project, error.message ?: "The search failed.", "Find Hapanta Project Usages",
                    )
                }
            }
        }.queue()
    }

    internal fun show(project: Project, name: String, result: SearchResult) {
        val issues = result.filesWithDiagnostics
        val warning = when (issues) {
            0 -> ""
            1 -> "One file has diagnostics. Results may be incomplete."
            else -> "$issues files have diagnostics. Results may be incomplete."
        }
        if (result.usages.isEmpty()) {
            val message = listOf("No usages of ‘$name’ found in the project.", warning).filter { it.isNotEmpty() }
            Messages.showInfoMessage(project, message.joinToString("\n"), "Find Hapanta Project Usages")
            return
        }
        val display = UsageViewPresentation().apply {
            tabText = "Hapanta · $name"
            searchString = name
            codeUsagesString = "Usages of $name"
            scopeText = warning.ifEmpty { "Project" }
            isCodeUsages = true
            isOpenInNewTab = true
        }
        UsageViewManager.getInstance(project).showUsages(emptyArray(), result.usages.toTypedArray(), display)
    }
}
