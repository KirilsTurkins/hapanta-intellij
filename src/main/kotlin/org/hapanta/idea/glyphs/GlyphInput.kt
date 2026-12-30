package org.hapanta.idea.glyphs

import com.intellij.codeInsight.editorActions.TypedHandlerDelegate
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.Caret
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.intellij.psi.PsiFile
import org.hapanta.idea.language.HapantaFileType
import org.hapanta.idea.settings.HapantaSettings

/** Decide once per keystroke. IDEA then calls beforeSelectionRemoved once for each caret. */
internal class GlyphInput : TypedHandlerDelegate(), DumbAware, Disposable {
    private class Prefix(editor: Editor, val selections: Map<Caret, String?>) {
        private val stamp = editor.document.modificationStamp
        private val offsets = editor.caretModel.allCarets.associateWith { it.offset }

        fun matches(editor: Editor): Boolean {
            if (stamp != editor.document.modificationStamp || offsets.size != editor.caretModel.caretCount) return false
            return editor.caretModel.allCarets.all { caret ->
                !caret.hasSelection() && offsets[caret] == caret.offset && caret.offset > 0 &&
                    editor.document.charsSequence[caret.offset - 1] == GlyphCatalog.LEADER
            }
        }
    }

    private class Stroke(val prefix: Prefix?, val selections: Map<Caret, String?>) {
        var remaining = selections.size
    }

    private val pending = Key.create<Prefix>("hapanta.glyphPrefix")
    private val typing = Key.create<Stroke>("hapanta.glyphStroke")

    override fun newTypingStarted(c: Char, editor: Editor, context: DataContext) {
        // An interrupted typing action must not consume a later keystroke.
        if (editor.getUserData(typing) != null) editor.putUserData(typing, null)
        val previous = editor.getUserData(pending)
        if (previous == null && c != GlyphCatalog.LEADER) return
        editor.putUserData(pending, null)
        val project = editor.project ?: return
        val document = editor.document
        if (editor.isViewer || !editor.isInsertMode || !document.isWritable ||
            FileDocumentManager.getInstance().getFile(document)?.fileType !== HapantaFileType ||
            !HapantaSettings.get(project).glyphLeader
        ) return

        val prefix = previous?.takeIf { it.matches(editor) }
        if (c != GlyphCatalog.LEADER && (prefix == null || c != ' ' && GlyphCatalog.shortcut(c) == null)) return
        val selections = prefix?.selections ?: editor.caretModel.allCarets.associateWith { it.selectedText }
        editor.putUserData(typing, Stroke(prefix, selections))
    }

    override fun checkAutoPopup(c: Char, project: Project, editor: Editor, file: PsiFile) =
        if (editor.getUserData(typing) != null) Result.STOP else Result.CONTINUE

    override fun isImmediatePaintingEnabled(editor: Editor, c: Char, context: DataContext) =
        editor.getUserData(pending) == null

    override fun beforeSelectionRemoved(c: Char, project: Project, editor: Editor, file: PsiFile): Result {
        val stroke = editor.getUserData(typing) ?: return Result.CONTINUE
        val caret = editor.caretModel.currentCaret
        val first = stroke.prefix == null
        val picker = !first && c == GlyphCatalog.LEADER
        val selected = stroke.selections[caret]
        val glyph = if (first) null else GlyphCatalog.shortcut(c)
        val text = when {
            picker -> selected.orEmpty()
            glyph != null -> glyph.insertion(selected)
            else -> GlyphCatalog.LEADER.toString()
        }

        val start = if (first) caret.selectionStart else caret.offset - 1
        val end = if (first) caret.selectionEnd else caret.offset
        editor.document.replaceString(start, end, text)
        caret.removeSelection()
        caret.moveToOffset(start + text.length - if (glyph?.paired == true) 1 else 0)
        if (picker && selected != null) caret.setSelection(start, start + selected.length)

        if (--stroke.remaining == 0) {
            editor.putUserData(typing, null)
            if (first) editor.putUserData(pending, Prefix(editor, stroke.selections))
            if (picker) openPicker(project, editor)
        }
        return Result.STOP
    }

    private fun openPicker(project: Project, editor: Editor) {
        val stamp = editor.document.modificationStamp
        ApplicationManager.getApplication().invokeLater {
            if (!editor.isDisposed && !project.isDisposed && editor.document.modificationStamp == stamp) {
                GlyphPicker(project, editor).show()
            }
        }
    }

    override fun dispose() {
        for (editor in EditorFactory.getInstance().allEditors) {
            editor.putUserData(pending, null)
            editor.putUserData(typing, null)
        }
    }
}
