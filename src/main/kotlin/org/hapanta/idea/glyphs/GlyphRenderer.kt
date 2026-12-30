package org.hapanta.idea.glyphs

import com.intellij.util.ui.JBUI
import org.hapanta.idea.editor.CodeFonts
import java.awt.BorderLayout
import java.awt.Component
import javax.swing.JLabel
import javax.swing.JList
import javax.swing.JPanel
import javax.swing.ListCellRenderer

/** Fixed symbol column, UI font for names, and a right-aligned chord. */
internal class GlyphRenderer : JPanel(BorderLayout(JBUI.scale(8), 0)), ListCellRenderer<Glyph> {
    private val symbol = JLabel("", JLabel.CENTER)
    private val title = JLabel()
    private val chord = JLabel()

    init {
        border = JBUI.Borders.empty(2, 6, 2, 10)
        add(symbol, BorderLayout.WEST)
        add(title, BorderLayout.CENTER)
        add(chord, BorderLayout.EAST)
    }

    override fun getListCellRendererComponent(
        list: JList<out Glyph>, value: Glyph, index: Int, selected: Boolean, focus: Boolean,
    ): Component {
        background = if (selected) list.selectionBackground else list.background
        val color = if (selected) list.selectionForeground else list.foreground
        symbol.foreground = color
        symbol.text = value.spelling
        symbol.font = CodeFonts.forText(value.spelling, list.font.size + JBUI.scale(4))
        symbol.preferredSize = JBUI.size(32, 24)
        title.text = value.name
        title.foreground = color
        chord.text = value.shortcuts
        chord.font = CodeFonts.forText(value.shortcuts, list.font.size)
        chord.foreground = if (selected) color else JBUI.CurrentTheme.ContextHelp.FOREGROUND
        getAccessibleContext().accessibleName = listOf(value.spelling, value.name, value.shortcuts).joinToString(" ")
        return this
    }
}
