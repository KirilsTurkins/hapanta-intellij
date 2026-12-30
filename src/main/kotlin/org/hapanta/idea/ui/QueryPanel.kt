package org.hapanta.idea.ui

import com.intellij.openapi.Disposable
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.event.HierarchyEvent
import java.nio.file.Path
import javax.swing.JPanel

/** Load the page when it becomes visible and cancel detail work whenever its contents change. */
internal abstract class QueryPanel<T : Any>(
    protected val project: Project,
    private val title: String,
) : JPanel(BorderLayout()), Disposable {
    private val page = LatestQuery(project)
    protected val selection = LatestQuery(project)
    private var requested = false
    private var disposed = false
    protected val status = JBLabel().apply {
        border = JBUI.Borders.empty(5, 9)
        foreground = JBUI.CurrentTheme.ContextHelp.FOREGROUND
    }

    init {
        add(status, BorderLayout.SOUTH)
        addHierarchyListener { event ->
            val showingChanged = event.changeFlags and HierarchyEvent.SHOWING_CHANGED.toLong() != 0L
            if (showingChanged && isShowing && !requested) refresh()
        }
    }

    protected abstract fun query(): T
    protected abstract fun display(result: T)
    protected abstract fun showProblem(message: String)

    fun invalidateData() {
        page.cancel()
        selection.cancel()
        requested = false
        if (isShowing) refresh()
    }

    fun refresh() {
        if (disposed || project.isDisposed) return
        selection.cancel()
        requested = true
        status.text = "$title…"
        page.submit(
            title, ::query, ::display,
            failed = { problem ->
                showProblem(problem)
                status.text = "Use Refresh to try again"
            },
            cancelled = { status.text = "Cancelled" },
        )
    }

    protected fun <R : Any> inspect(title: String, load: () -> R, display: (R) -> Unit) {
        if (disposed) return
        status.text = "$title…"
        selection.submit(
            title, load, display,
            failed = { status.text = it },
            cancelled = { status.text = "Cancelled" },
        )
    }

    override fun dispose() {
        disposed = true
        page.cancel()
        selection.cancel()
    }

    protected fun openFile(path: Path, line: Int = 1) {
        LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path)?.let {
            OpenFileDescriptor(project, it, (line - 1).coerceAtLeast(0), 0).navigate(true)
        } ?: run { status.text = "Source file unavailable at $path" }
    }
}
