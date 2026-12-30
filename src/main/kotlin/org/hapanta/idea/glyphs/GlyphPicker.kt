package org.hapanta.idea.glyphs

import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.popup.JBPopup
import com.intellij.openapi.ui.popup.JBPopupFactory
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.Key
import com.intellij.ui.JBSplitter
import com.intellij.ui.components.JBLabel
import com.intellij.util.ui.JBUI
import org.hapanta.idea.ui.DetailsPane
import org.hapanta.idea.ui.SearchResults
import java.awt.BorderLayout
import javax.swing.JPanel

internal class GlyphPicker(private val project: Project, private val editor: Editor, preset: String = "") {
    private val version = editor.document.modificationStamp
    private val details = DetailsPane()
    private val results = SearchResults(
        "Glyph, name, shortcut, example or Unicode code point", "glyphs",
        GlyphRenderer(), GlyphCatalog::search, ::describe, ::insert,
    )
    private val popup: JBPopup

    init {
        val content = JPanel(BorderLayout(0, JBUI.scale(8))).apply {
            border = JBUI.Borders.empty(10)
            add(results.search, BorderLayout.NORTH)
            add(JBSplitter(false, "Hapanta.Glyphs.Split", 0.51f).apply {
                firstComponent = results.pane
                secondComponent = details
            }, BorderLayout.CENTER)
            add(JBLabel("↑ ↓  Browse      Enter  Insert      Esc  Close").apply {
                foreground = JBUI.CurrentTheme.ContextHelp.FOREGROUND
            }, BorderLayout.SOUTH)
            preferredSize = JBUI.size(660, 410)
        }
        popup = JBPopupFactory.getInstance().createComponentPopupBuilder(content, results.search)
            .setTitle("Search Hapanta Glyphs")
            .setRequestFocus(true).setResizable(true).setMovable(true).createPopup()
        if (preset.isEmpty()) results.refresh() else results.search.text = preset
    }

    fun show(): JBPopup {
        active(editor)?.cancel()
        editor.putUserData(current, popup)
        Disposer.register(popup) {
            if (active(editor) === popup) editor.putUserData(current, null)
        }
        popup.showInBestPositionFor(editor)
        return popup
    }

    companion object {
        private val current = Key.create<JBPopup>("hapanta.glyphPicker")
        fun active(editor: Editor): JBPopup? = editor.getUserData(current)
    }

    private fun describe(glyph: Glyph?) {
        if (glyph == null) {
            details.show("No matches") {
                paragraph("Try a name such as reshape, a shortcut or a code point such as U+00D7.")
            }
            return
        }
        details.show(glyph.name, glyph.category) {
            symbol(glyph.spelling)
            field("Unicode", glyph.unicode)
            field("Shortcut", glyph.shortcuts)
            paragraph(glyph.description)
            signature(glyph.example)
        }
    }

    private fun insert(glyph: Glyph) {
        if (popup.isDisposed) return
        popup.cancel()
        val document = editor.document
        if (editor.isDisposed || editor.isViewer) return
        if (!document.isWritable || document.modificationStamp != version) return
        WriteCommandAction.runWriteCommandAction(project, "Insert Hapanta glyph", null, {
            editor.caretModel.runForEachCaret({ caret ->
                val start = caret.selectionStart
                val text = glyph.insertion(caret.selectedText)
                document.replaceString(start, caret.selectionEnd, text)
                caret.moveToOffset(start + text.length - if (glyph.paired) 1 else 0)
                caret.removeSelection()
            }, true)
        })
    }
}
