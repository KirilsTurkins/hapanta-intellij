package org.hapanta.idea.ui

import com.intellij.ui.DocumentAdapter
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.JBUI
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.DefaultListModel
import javax.swing.JComponent
import javax.swing.KeyStroke
import javax.swing.ListCellRenderer
import javax.swing.ListSelectionModel
import javax.swing.SwingUtilities
import javax.swing.event.DocumentEvent

/** Keep typing focus in the search box while navigating either catalog. */
internal class SearchResults<T : Any>(
    prompt: String,
    noun: String,
    renderer: ListCellRenderer<T>,
    private val filter: (String) -> List<T>,
    private val describe: (T?) -> Unit,
    private val accept: (T) -> Unit,
) {
    val search = JBTextField().apply {
        emptyText.text = prompt
        accessibleContext.accessibleName = prompt
    }
    private val model = DefaultListModel<T>()
    private val list = JBList(model).apply {
        selectionMode = ListSelectionModel.SINGLE_SELECTION
        accessibleContext.accessibleName = "Matching $noun"
        emptyText.text = "No matching $noun"
        cellRenderer = renderer
    }
    val pane = JBScrollPane(list).apply { border = JBUI.Borders.empty() }

    init {
        list.addListSelectionListener { if (!it.valueIsAdjusting) describe(list.selectedValue) }
        list.addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(event: MouseEvent) {
                if (event.clickCount != 2 || !SwingUtilities.isLeftMouseButton(event)) return
                val index = list.locationToIndex(event.point)
                if (index >= 0 && list.getCellBounds(index, index).contains(event.point)) accept(model[index])
            }
        })
        search.document.addDocumentListener(object : DocumentAdapter() {
            override fun textChanged(event: DocumentEvent) = refresh()
        })
        search.addActionListener { submit() }
        list.onKey(KeyEvent.VK_ENTER) { submit() }
        search.onKey(KeyEvent.VK_DOWN) { move(1) }
        search.onKey(KeyEvent.VK_UP) { move(-1) }
        search.onKey(KeyEvent.VK_PAGE_DOWN) { move(pageSize()) }
        search.onKey(KeyEvent.VK_PAGE_UP) { move(-pageSize()) }
    }

    fun refresh() {
        val matches = filter(search.text.trim())
        list.valueIsAdjusting = true
        try {
            model.clear()
            model.addAll(matches)
            if (matches.isNotEmpty()) {
                list.selectedIndex = 0
                list.ensureIndexIsVisible(0)
            }
        } finally {
            list.valueIsAdjusting = false
        }
        if (matches.isEmpty()) describe(null)
    }

    private fun submit() = list.selectedValue?.let(accept) ?: Unit

    private fun pageSize() = (list.lastVisibleIndex - list.firstVisibleIndex).coerceAtLeast(1)

    private fun move(delta: Int) {
        if (model.isEmpty) return
        val next = (list.selectedIndex + delta).coerceIn(0, model.size() - 1)
        list.selectedIndex = next
        list.ensureIndexIsVisible(next)
    }

    private fun JComponent.onKey(key: Int, action: () -> Unit) =
        registerKeyboardAction({ action() }, KeyStroke.getKeyStroke(key, 0), JComponent.WHEN_FOCUSED)
}
