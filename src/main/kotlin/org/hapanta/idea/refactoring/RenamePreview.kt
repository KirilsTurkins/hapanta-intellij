package org.hapanta.idea.refactoring

import com.intellij.diff.DiffContentFactory
import com.intellij.diff.DiffManager
import com.intellij.diff.requests.SimpleDiffRequest
import com.intellij.diff.util.DiffUserDataKeys
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBUI
import org.hapanta.idea.language.HapantaFileType
import java.awt.BorderLayout
import java.nio.file.Path
import javax.swing.JPanel

/** Show compiler-verified changes without modifying live documents. */
internal class RenamePreview(
    private val project: Project,
    private val plan: RenamePlan,
) : DialogWrapper(project) {
    private val changes = plan.edits.entries.sortedByDescending { it.value.definitions }
    private val diff = DiffManager.getInstance().createRequestPanel(project, disposable, null)

    init {
        title = plan.title
        setOKButtonText("Apply Rename")
        init()
        preview(0)
    }

    override fun createCenterPanel() = JPanel(BorderLayout(0, JBUI.scale(8))).apply {
        val root = project.basePath?.let(Path::of)
        val items = changes.map { (source, edit) ->
            val path = if (root != null && source.path.startsWith(root)) root.relativize(source.path) else source.path
            "$path  (${edit.occurrences.size})"
        }
        val files = ComboBox(items.toTypedArray())
        files.accessibleContext.accessibleName = "Changed files"
        files.addActionListener { if (files.selectedIndex >= 0) preview(files.selectedIndex) }
        val summary = "Definitions  ${plan.definitions}     Occurrences  ${plan.occurrences}     Files  ${changes.size}"
        add(JPanel(BorderLayout(JBUI.scale(12), 0)).apply {
            add(files, BorderLayout.CENTER)
            add(JBLabel(summary), BorderLayout.EAST)
        }, BorderLayout.NORTH)
        add(diff.component, BorderLayout.CENTER)
        val scope = if (plan.shared) {
            "Only indexed sources in this project will change. External callers may need updates."
        } else {
            "All definitions of this binding will change together."
        }
        add(JBLabel(scope), BorderLayout.SOUTH)
        preferredSize = JBUI.size(800, 432)
    }

    private fun preview(index: Int) {
        val (source, edit) = changes[index]
        val factory = DiffContentFactory.getInstance()
        fun content(text: String) = factory.create(project, text, HapantaFileType)
        val request = SimpleDiffRequest(plan.title, content(source.text), content(edit.preview), "Before", "After")
        request.putUserData(DiffUserDataKeys.FORCE_READ_ONLY, true)
        diff.setRequest(request)
    }
}
