package org.hapanta.idea.archive

import com.intellij.icons.AllIcons
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.ColoredListCellRenderer
import com.intellij.ui.JBSplitter
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.components.ActionLink
import com.intellij.util.ui.JBUI
import org.hapanta.idea.settings.HapantaConfigurable
import org.hapanta.idea.toolchain.HapantaToolchain
import org.hapanta.idea.ui.DetailsPane
import org.hapanta.idea.ui.QueryPanel
import org.hapanta.idea.ui.SearchResults
import java.awt.BorderLayout
import java.awt.datatransfer.StringSelection
import javax.swing.JList
import javax.swing.JPanel

internal class ArchiveViewer(project: Project, private val file: VirtualFile) :
    QueryPanel<ArchiveReport>(project, "Inspecting Hapanta archive") {
    private val details = DetailsPane()
    private var report: ArchiveReport? = null
    private val results = SearchResults(
        "Search by name, visibility or digest", "items", Renderer(),
        { text -> report?.search(text).orEmpty() }, ::describe, ::describe,
    )
    val search get() = results.search

    init {
        add(JPanel(BorderLayout(JBUI.scale(12), 0)).apply {
            border = JBUI.Borders.empty(8)
            add(results.search)
            add(ActionLink("Refresh") { refresh() }, BorderLayout.EAST)
        }, BorderLayout.NORTH)
        add(JBSplitter(false, "Hapanta.Archive.Split", 0.38f).apply {
            firstComponent = results.pane
            secondComponent = details
        }, BorderLayout.CENTER)
    }

    override fun query(): ArchiveReport {
        val kind = requireNotNull(ArchiveKind.forExtension(file.extension)) { "Expected a .hir or .hlib file." }
        val path = file.toNioPath()
        val command = HapantaToolchain.command(project, path.parent, listOf(kind.command, path.toString(), "--json"))
        return ArchiveReport.parse(HapantaToolchain.capture(command, 30_000).stdout, kind)
    }

    override fun display(result: ArchiveReport) {
        report = result
        results.refresh()
        val count = result.contents.size
        val summary = if (count == 1) "1 item" else "$count items"
        status.text = "${result.overview.title}  ·  $summary  ·  Read-only"
    }

    override fun showProblem(message: String) {
        report = null
        results.refresh()
        details.show("Cannot inspect ${file.name}") {
            paragraph(message)
            link("Hapanta settings", AllIcons.General.Settings) { HapantaConfigurable.show(project) }
        }
    }

    private fun describe(item: ArchiveItem?) {
        if (item == null) {
            details.show("No matches") { paragraph("Clear the search field to see the archive overview.") }
            return
        }
        details.show(item.title, item.category) {
            for ((label, value) in item.fields) field(label, value)
            if (item.digest != null) {
                paragraph(item.digestTitle)
                signature(item.digest)
                link("Copy ${item.digestTitle.lowercase()}", AllIcons.Actions.Copy) {
                    CopyPasteManager.getInstance().setContents(StringSelection(item.digest))
                }
            }
        }
    }

    private class Renderer : ColoredListCellRenderer<ArchiveItem>() {
        override fun customizeCellRenderer(
            list: JList<out ArchiveItem>,
            value: ArchiveItem,
            index: Int,
            selected: Boolean,
            hasFocus: Boolean,
        ) {
            border = JBUI.Borders.empty(5, 8)
            append(value.title, SimpleTextAttributes.REGULAR_BOLD_ATTRIBUTES)
            append("  ${value.category}", SimpleTextAttributes.GRAYED_ATTRIBUTES)
        }
    }
}
