package org.hapanta.idea.settings

import com.intellij.execution.ExecutionException
import com.intellij.ide.BrowserUtil
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.EditorNotificationPanel
import com.intellij.ui.EditorNotificationProvider
import org.hapanta.idea.language.isHapantaSource
import org.hapanta.idea.toolchain.CompanionTool
import org.hapanta.idea.toolchain.HapantaToolchain
import java.util.function.Function
import javax.swing.JComponent

internal class InstallationNotification : EditorNotificationProvider, DumbAware {
    override fun collectNotificationData(project: Project, file: VirtualFile): Function<FileEditor, JComponent>? {
        if (!file.isHapantaSource() || !HapantaToolchain.isTrusted(project)) return null
        val settings = HapantaSettings.get(project)
        val message = try {
            val kit = HapantaToolchain.resolve(project)
            if (!settings.languageServer || kit.has(CompanionTool.LSP)) return null
            "The selected Hapanta installation does not include the language server."
        } catch (error: ExecutionException) {
            error.message ?: "Choose a Hapanta compiler."
        }
        return Function { editor ->
            EditorNotificationPanel(editor, EditorNotificationPanel.Status.Warning).apply {
                text = message
                createActionLabel("Configure Hapanta") { HapantaConfigurable.show(project) }
                createActionLabel("Get Hapanta 1") { BrowserUtil.browse(HapantaLinks.release) }
            }
        }
    }
}
