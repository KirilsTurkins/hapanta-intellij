package org.hapanta.idea.glyphs

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.project.DumbAwareAction
import org.hapanta.idea.language.HapantaFileType

internal open class SearchGlyphs : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(event: AnActionEvent) {
        val editor = event.getData(CommonDataKeys.EDITOR)
        event.presentation.isEnabledAndVisible = editor != null && !editor.isViewer &&
                event.getData(CommonDataKeys.VIRTUAL_FILE)?.fileType === HapantaFileType
    }

    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        val editor = event.getData(CommonDataKeys.EDITOR) ?: return
        GlyphPicker(project, editor, query(event)).show()
    }

    protected open fun query(event: AnActionEvent) = ""
}

internal class DescribeGlyph : SearchGlyphs() {
    override fun query(event: AnActionEvent): String {
        val file = event.getData(CommonDataKeys.PSI_FILE) ?: return ""
        val offset = event.getData(CommonDataKeys.EDITOR)?.caretModel?.offset ?: return ""
        return (file.glyphAt(offset) ?: file.glyphAt(offset - 1))?.spelling.orEmpty()
    }
}
