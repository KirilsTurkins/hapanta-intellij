package org.hapanta.idea.archive

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.fileChooser.FileChooser
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.ui.Messages

internal class InspectArchive : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(event: AnActionEvent) {
        event.presentation.isEnabled = event.project != null
    }

    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        val descriptor = FileChooserDescriptorFactory.singleFile()
            .withTitle("Inspect a Hapanta Library or Release")
            .withFileFilter { ArchiveKind.forExtension(it.extension) != null }
        FileChooser.chooseFile(descriptor, project, event.getData(CommonDataKeys.VIRTUAL_FILE)) { selected ->
            if (selected.fileType === ArchiveFileType) {
                OpenFileDescriptor(project, selected).navigate(true)
            } else {
                Messages.showWarningDialog(
                    project, "Choose a Hapanta .hlib library or .hir release.", "Unknown Archive",
                )
            }
        }
    }
}
