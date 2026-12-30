package org.hapanta.idea.lsp

import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.newvfs.BulkFileListener
import com.intellij.openapi.vfs.newvfs.events.VFileEvent
import com.intellij.openapi.vfs.newvfs.events.VFileMoveEvent
import com.intellij.openapi.vfs.newvfs.events.VFilePropertyChangeEvent
import com.intellij.psi.PsiManager
import org.hapanta.idea.analysis.HapantaAnnotator
import org.hapanta.idea.language.isHapantaSource
import org.hapanta.idea.toolwindow.HapantaWindow
import java.nio.file.Path

/** Include both sides of a rename. A dependency can stop resolving when the old path disappears. */
internal class SourceChanges : BulkFileListener {
    override fun after(events: List<VFileEvent>) {
        val paths = buildSet {
            fun record(name: String) {
                if (name.endsWith(".hap", true) || name.endsWith(".hlib") || name.endsWith("/workspace.lock")) {
                    add(Path.of(name))
                }
            }
            for (event in events) {
                if (event.fileSystem !is LocalFileSystem) continue
                record(event.path)
                when (event) {
                    is VFileMoveEvent -> record(event.oldPath)
                    is VFilePropertyChangeEvent -> if (event.isRename) record(event.oldPath)
                }
            }
        }
        if (paths.isEmpty()) return
        ApplicationManager.getApplication().invokeLater {
            for (project in ProjectManager.getInstance().openProjects) {
                if (project.isDisposed) continue
                val root = project.basePath?.let(Path::of)
                val workspaceChanged = root != null && paths.any {
                    it.startsWith(root) && (it.toString().endsWith(".hlib") || it.fileName.toString() in manifests)
                }
                refresh(project, paths, workspaceChanged)
            }
        }
    }

    companion object {
        private val manifests = setOf("package.hap", "workspace.hap", "workspace.lock")

        fun dependenciesRestored(project: Project) = refresh(project, emptySet(), true)

        private fun refresh(project: Project, paths: Set<Path>, workspaceChanged: Boolean) {
            if (workspaceChanged) HapantaWindow.refresh(project, workspaceOnly = true)
            val sources = FileEditorManager.getInstance(project).openFiles.filter { it.isHapantaSource() }
            if (sources.isEmpty()) return
            if (workspaceChanged) HapantaLsp.restart(project)
            for (file in sources) {
                val psi = PsiManager.getInstance(project).findFile(file) ?: continue
                val prior = psi.getUserData(HapantaAnnotator.RESULT)
                if (!workspaceChanged && file.toNioPath() !in paths &&
                    prior?.analysis?.dependencies?.any { it in paths } != true
                ) continue
                // Keep the previous hints for comparison, so disappearing hints trigger a repaint too.
                if (prior != null) psi.putUserData(HapantaAnnotator.RESULT, prior.copy(reusable = false))
                DaemonCodeAnalyzer.getInstance(project).restart(psi, this)
            }
        }
    }
}
