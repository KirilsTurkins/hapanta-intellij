package org.hapanta.idea.toolwindow

import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.FileEditorManagerEvent
import com.intellij.openapi.fileEditor.FileEditorManagerListener
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.ui.content.ContentFactory
import org.hapanta.idea.language.HapantaFileType
import org.hapanta.idea.library.LibraryPage
import org.hapanta.idea.settings.HapantaConfigurable
import org.hapanta.idea.ui.QueryPanel
import org.hapanta.idea.workspace.WorkspacePage

internal class HapantaWindow : ToolWindowFactory, DumbAware {
    override fun shouldBeAvailable(project: Project): Boolean {
        val root = project.basePath?.let { LocalFileSystem.getInstance().findFileByPath(it) }
        return root?.children?.any { it.extension == "hap" } == true ||
                FileEditorManager.getInstance(project).openFiles.any { it.fileType === HapantaFileType }
    }

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val workspace = WorkspacePage(project)
        val library = LibraryPage(project)
        val factory = ContentFactory.getInstance()
        val manager = toolWindow.contentManager
        manager.addContent(factory.createContent(workspace, "Workspace", false).apply { setDisposer(workspace) })
        manager.addContent(factory.createContent(library, "Standard Library", false).apply { setDisposer(library) })
        toolWindow.setTitleActions(
            listOf(
                object : DumbAwareAction("Refresh", "Reload from the Hapanta installation", AllIcons.Actions.Refresh) {
                    override fun actionPerformed(event: AnActionEvent) {
                        (manager.selectedContent?.component as? QueryPanel<*>)?.refresh()
                    }
                },
                object :
                    DumbAwareAction("Hapanta Settings", "Configure the Hapanta toolchain", AllIcons.General.Settings) {
                    override fun actionPerformed(event: AnActionEvent) = HapantaConfigurable.show(project)
                },
            )
        )
        val connection = project.messageBus.connect(toolWindow.disposable)
        connection.subscribe(FileEditorManagerListener.FILE_EDITOR_MANAGER, object : FileEditorManagerListener {
            override fun selectionChanged(event: FileEditorManagerEvent) {
                if (event.newFile?.fileType === HapantaFileType) workspace.follow(event.newFile)
            }
        })
    }

    class OnOpen : FileEditorManagerListener {
        override fun fileOpened(source: FileEditorManager, file: VirtualFile) {
            if (file.fileType === HapantaFileType) {
                val window = ToolWindowManager.getInstance(source.project).getToolWindow(ID) ?: return
                if (!window.isAvailable) window.setAvailable(true)
            }
        }
    }

    companion object {
        const val ID = "Hapanta"

        /** Invalidate visible data without constructing a window the user has never opened. */
        fun refresh(project: Project, workspaceOnly: Boolean = false) {
            val window = ToolWindowManager.getInstance(project).getToolWindow(ID) ?: return
            val contents = window.contentManagerIfCreated?.contents ?: return
            for (content in contents) {
                val page = content.component as? QueryPanel<*> ?: continue
                if (!workspaceOnly || page is WorkspacePage) page.invalidateData()
            }
        }
    }
}

internal abstract class ShowHapantaWindow(private val tab: Int) : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT
    override fun update(event: AnActionEvent) {
        event.presentation.isEnabled = event.project != null
    }

    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        open(project, tab)
    }

    class Workspace : ShowHapantaWindow(0)
    class Library : ShowHapantaWindow(1)

    companion object {
        fun library(project: Project, name: String) = open(project, 1, name)

        private fun open(project: Project, tab: Int, name: String? = null) {
            val window = ToolWindowManager.getInstance(project).getToolWindow(HapantaWindow.ID) ?: return
            window.setAvailable(true)
            window.activate {
                val manager = window.contentManager
                val content = manager.getContent(tab) ?: return@activate
                manager.setSelectedContent(content)
                (content.component as? LibraryPage)?.focusSearch(name)
            }
        }
    }
}
