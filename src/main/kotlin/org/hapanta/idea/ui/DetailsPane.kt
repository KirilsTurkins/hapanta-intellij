package org.hapanta.idea.ui

import com.intellij.ui.components.ActionLink
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.WrapLayout
import org.hapanta.idea.editor.CodeFonts
import java.awt.BorderLayout
import java.awt.FlowLayout
import javax.swing.Icon
import javax.swing.JEditorPane
import javax.swing.JPanel
import javax.swing.JTextPane
import javax.swing.text.SimpleAttributeSet
import javax.swing.text.StyleConstants

/** Selectable plain text, including untrusted workspace descriptions and library comments. */
internal class DetailsPane : JPanel(BorderLayout()) {
    private val body = object : JTextPane() {
        override fun getScrollableTracksViewportWidth() = true
    }.apply {
        isEditable = false
        isOpaque = false
        border = JBUI.Borders.empty(9, 12)
        putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, true)
        font = JBUI.Fonts.label()
    }
    private val actions = JPanel(WrapLayout(FlowLayout.LEADING, JBUI.scale(12), JBUI.scale(5)))

    init {
        add(JBScrollPane(body).apply { border = JBUI.Borders.empty() }, BorderLayout.CENTER)
        add(actions, BorderLayout.SOUTH)
    }

    fun show(title: String, subtitle: String = "", content: DetailsPane.() -> Unit = {}) {
        body.text = ""
        actions.removeAll()
        write(title) {
            StyleConstants.setBold(this, true)
            StyleConstants.setFontSize(this, body.font.size + JBUI.scale(1))
        }
        if (subtitle.isNotBlank()) muted("\n$subtitle")
        content()
        actions.isVisible = actions.componentCount > 0
        body.caretPosition = 0
        revalidate()
        repaint()
    }

    fun paragraph(text: String) {
        if (text.isNotBlank()) write("\n\n$text")
    }

    fun signature(text: String) {
        if (text.isNotBlank()) write("\n\n$text") {
            StyleConstants.setFontFamily(this, CodeFonts.forText(text, body.font.size).family)
        }
    }

    fun symbol(spelling: String) {
        val size = body.font.size + JBUI.scale(11)
        write("\n\n$spelling") {
            StyleConstants.setFontFamily(this, CodeFonts.forText(spelling, size).family)
            StyleConstants.setFontSize(this, size)
        }
    }

    fun field(label: String, value: String?) {
        if (value.isNullOrBlank()) return
        muted("\n$label  ")
        write(value)
    }

    fun link(title: String, icon: Icon? = null, action: () -> Unit) {
        actions.add(ActionLink(title).apply {
            this.icon = icon
            addActionListener { action() }
        })
    }

    private fun muted(text: String) = write(text) {
        StyleConstants.setForeground(this, JBUI.CurrentTheme.ContextHelp.FOREGROUND)
    }

    private fun write(text: String, attributes: SimpleAttributeSet.() -> Unit = {}) {
        val document = body.styledDocument
        document.insertString(document.length, text, SimpleAttributeSet().apply(attributes))
    }
}
