package org.hapanta.idea.library

import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.ui.ColoredListCellRenderer
import com.intellij.ui.JBSplitter
import com.intellij.ui.SimpleTextAttributes
import com.intellij.util.ui.JBUI
import org.hapanta.idea.library.LibrarySection.*
import org.hapanta.idea.ui.QueryPanel
import org.hapanta.idea.ui.SearchResults
import java.awt.BorderLayout
import java.awt.datatransfer.StringSelection
import javax.swing.JList
import javax.swing.JPanel

internal class LibraryPage(project: Project) : QueryPanel<LibraryCatalog>(project, "Indexing the standard library") {
    private val queries = LibraryQueries(project)
    private var catalog: LibraryCatalog? = null
    private var requestedName: String? = null
    private val details = LibraryDetails(::openFile, ::browse, ::copyName, ::trace)
    private var summary = ""
    private val results = SearchResults(
        "Search name or documentation", "entries", Renderer(), ::filter, ::describe, ::openSource,
    )
    private val sections = ComboBox(LibrarySection.entries.toTypedArray())
    private val section get() = sections.getItemAt(sections.selectedIndex)

    init {
        sections.accessibleContext.accessibleName = "Library section"
        sections.addActionListener {
            results.search.text = ""
            reload()
        }
        add(JPanel(BorderLayout(JBUI.scale(6), 0)).apply {
            border = JBUI.Borders.empty(7, 8)
            add(sections, BorderLayout.WEST)
            add(results.search, BorderLayout.CENTER)
        }, BorderLayout.NORTH)
        add(JBSplitter(true, "Hapanta.Library.Split", 0.5f).apply {
            firstComponent = results.pane
            secondComponent = details.pane
        }, BorderLayout.CENTER)
        describe(null)
    }

    override fun query() = queries.catalog()

    override fun display(result: LibraryCatalog) {
        catalog = result
        reload()
        requestedName?.let(::focusSearch)
    }

    override fun showProblem(message: String) {
        catalog = null
        results.refresh()
        details.pane.show("Library unavailable") { paragraph(message) }
    }

    fun focusSearch(name: String?) {
        val data = catalog
        requestedName = if (data == null) name else null
        if (data != null && name != null) {
            val member = data.symbols.any { it.qualifiedName == name }
            browse(if (member) SYMBOLS else MODULES, name)
        } else {
            results.search.requestFocusInWindow()
        }
    }

    fun browse(destination: LibrarySection, text: String) {
        if (section != destination) sections.selectedItem = destination
        results.search.text = text
        results.search.selectAll()
        results.search.requestFocusInWindow()
    }

    private fun reload() {
        selection.cancel()
        results.refresh()
        val data = catalog ?: return
        if (section == HELPERS && data.helpers == null) {
            // The helper report traces references across the whole library and is much slower than the index.
            inspect("Finding internal helpers", queries::helpers) {
                catalog = data.copy(helpers = it)
                results.refresh()
            }
        }
    }

    private fun filter(text: String): List<LibraryItem> {
        val entries = catalog?.items(section).orEmpty()
        val query = text.lowercase()
        val words = query.split(Regex("\\s+"))
        val matches = if (query.isBlank()) entries else entries.filter { it.matches(words) }.sortedBy { it.rank(query) }
        summary = "${matches.size} of ${entries.size} ${section.toString().lowercase()}"
        return matches
    }

    private fun describe(entry: LibraryItem?) {
        if (catalog == null) {
            details.pane.show("Standard library")
            return
        }
        if (section == HELPERS && catalog?.helpers == null) {
            details.pane.show("Internal helpers") { paragraph("Tracing callers in the installed standard library…") }
            return
        }
        selection.cancel()
        status.text = summary
        if (entry == null) {
            details.pane.show("No matching ${section.toString().lowercase()}")
        } else {
            details.show(entry)
        }
    }

    private fun trace(symbol: StandardSymbol) {
        inspect("Tracing native calls", { queries.bindings(symbol.qualifiedName) }) {
            details.show(symbol, it)
            status.text = if (it.calls.isEmpty()) "No native calls" else "Native bindings for ${symbol.member}"
        }
    }

    private fun copyName(name: String) {
        CopyPasteManager.getInstance().setContents(StringSelection(name))
        status.text = "Copied $name"
    }

    private fun openSource(entry: LibraryItem) {
        openFile(entry.file, entry.line)
    }

    private class Renderer : ColoredListCellRenderer<LibraryItem>() {
        override fun customizeCellRenderer(
            list: JList<out LibraryItem>,
            value: LibraryItem,
            index: Int,
            selected: Boolean,
            hasFocus: Boolean,
        ) {
            border = JBUI.Borders.empty(3, 8)
            append(value.title, SimpleTextAttributes.REGULAR_BOLD_ATTRIBUTES)
            if (value.subtitle.isNotEmpty()) append("  " + value.subtitle, SimpleTextAttributes.GRAYED_ATTRIBUTES)
        }
    }
}
