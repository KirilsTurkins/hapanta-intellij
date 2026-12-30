package org.hapanta.idea.archive

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorPolicy
import com.intellij.openapi.fileEditor.FileEditorProvider
import com.intellij.openapi.fileEditor.FileEditorState
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.UserDataHolderBase
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.VirtualFileManager
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import java.beans.PropertyChangeListener
import java.beans.PropertyChangeSupport

internal class ArchiveEditorProvider : FileEditorProvider, DumbAware {
    override fun accept(project: Project, file: VirtualFile) =
        file.isInLocalFileSystem && file.fileType === ArchiveFileType

    override fun getEditorTypeId() = "hapanta-archive"
    override fun getPolicy() = FileEditorPolicy.HIDE_DEFAULT_EDITOR
    override fun createEditor(project: Project, file: VirtualFile) = ArchiveEditor(project, file)
}

internal class ArchiveEditor(project: Project, private val source: VirtualFile) : UserDataHolderBase(), FileEditor {
    private val viewer = ArchiveViewer(project, source)
    private val changes = PropertyChangeSupport(this)

    init {
        val app = ApplicationManager.getApplication()
        app.messageBus.connect(this).subscribe(VirtualFileManager.VFS_CHANGES, object : BulkFileListener {
            override fun after(events: List<VFileEvent>) {
                if (events.none { it.file === source }) return
                app.invokeLater {
                    if (source.isValid) viewer.invalidateData()
                    else changes.firePropertyChange(FileEditor.getPropValid(), true, false)
                }
            }
        })
    }

    override fun getComponent() = viewer
    override fun getPreferredFocusedComponent() = viewer.search
    override fun getName() = "Hapanta archive"
    override fun getFile() = source
    override fun isValid() = source.isValid
    override fun isModified() = false
    override fun setState(state: FileEditorState) = Unit
    override fun addPropertyChangeListener(listener: PropertyChangeListener) =
        changes.addPropertyChangeListener(listener)

    override fun removePropertyChangeListener(listener: PropertyChangeListener) =
        changes.removePropertyChangeListener(listener)

    override fun dispose() = viewer.dispose()
}
