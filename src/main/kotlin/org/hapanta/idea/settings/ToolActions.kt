package org.hapanta.idea.settings

import com.intellij.ide.BrowserUtil
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.ui.EditorNotifications
import org.hapanta.idea.lsp.HapantaLsp

internal object HapantaLinks {
    private const val repository = "https://github.com/KirilsTurkins/hapanta"
    const val release = "$repository/releases/tag/hapanta-1"
    const val documentation = "$repository/blob/hapanta-1/docs/README.md"
}

internal class ConfigureHapanta : DumbAwareAction() {
    override fun actionPerformed(event: AnActionEvent) {
        event.project?.let(HapantaConfigurable::show)
    }
}

internal class RestartHapantaServer : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(event: AnActionEvent) {
        event.presentation.isEnabled = event.project?.let { HapantaSettings.get(it).languageServer } == true
    }

    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        HapantaLsp.restart(project)
        EditorNotifications.getInstance(project).updateAllNotifications()
    }
}

internal class OpenHapantaDocs : DumbAwareAction() {
    override fun actionPerformed(event: AnActionEvent) {
        BrowserUtil.browse(HapantaLinks.documentation)
    }
}
