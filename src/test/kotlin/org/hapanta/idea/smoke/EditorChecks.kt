package org.hapanta.idea.smoke

import com.intellij.codeInsight.template.TemplateManager
import com.intellij.codeInsight.template.impl.TemplateSettings
import com.intellij.ide.DataManager
import com.intellij.ide.fileTemplates.FileTemplateManager
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.application.EDT
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.command.undo.UndoManager
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.actionSystem.TypedAction
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.progress.EmptyProgressIndicator
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.psi.PsiManager
import com.intellij.psi.codeStyle.CodeStyleManager
import com.intellij.refactoring.rename.RenameHandlerRegistry
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBTextField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.hapanta.idea.analysis.Span
import org.hapanta.idea.editor.NewSourceFile
import org.hapanta.idea.glyphs.GlyphCatalog
import org.hapanta.idea.glyphs.GlyphPicker
import org.hapanta.idea.refactoring.HapantaRename
import org.hapanta.idea.refactoring.RenameSession
import org.hapanta.idea.settings.HapantaSettings
import org.hapanta.idea.toolchain.HapantaToolchain
import java.nio.file.Files
import javax.swing.JTextPane

internal suspend fun IdeFixture.checkEditor() {
    val scratch = Files.writeString(directory.resolve("editor.hap"), "values ← 2‿3‿4\nDouble unused ⇐ 2 × 100\n")
    val editor = open(scratch)
    checkInsight(editor)
    withContext(Dispatchers.EDT) { checkGlyphPicker(editor) }
    checkTyping(editor)
    checkFormatting(editor)
    checkRename(editor)
    checkFallback(editor)
    checkExample()
    checkDependencyUpdates()
    checkLineSeparators()
    checkNewFile()
    checkManifest()
}

private suspend fun IdeFixture.checkRename(editor: Editor) {
    val source = "Double n ← n × 2\nanswer ← Double 21\n"
    val session = withContext(Dispatchers.EDT) {
        replace(editor, source)
        editor.caretModel.moveToOffset(source.indexOf("n ×"))
        val context = DataManager.getInstance().getDataContext(editor.contentComponent)
        check(RenameHandlerRegistry.getInstance().getRenameHandlers(context).any { it is HapantaRename })
        val start = editor.caretModel.offset
        RenameSession(project, editor, psi(editor).virtualFile, Span(start, start + 1))
    }
    val rename = session.check("factor", EmptyProgressIndicator())
    withContext(Dispatchers.EDT) {
        check(session.apply(rename))
        check(editor.document.text == "Double factor ← factor × 2\nanswer ← Double 21\n")
        check(!session.apply(rename))
        val fileEditor = checkNotNull(FileEditorManager.getInstance(project).selectedEditor)
        UndoManager.getInstance(project).undo(fileEditor)
        check(editor.document.text == source) { editor.document.text }
    }
    println("Compiler-verified local rename, stale document protection and a single Undo passed")
}

private fun IdeFixture.checkGlyphPicker(editor: Editor) {
    val before = editor.document.text
    editor.selectionModel.setSelection(0, before.length)
    val popup = GlyphPicker(project, editor).show()
    try {
        val content = popup.content
        val search = content.child<JBTextField>()
        val list = content.child<JBList<*>>()
        check(list.model.size == GlyphCatalog.entries.size)
        list.selectedIndex = 2
        check("multiply" in content.child<JTextPane>().text)
        render(content, "glyphs", 680, 434)
        search.text = "⟨⟩"
        search.postActionEvent()
        check(editor.document.text == "⟨$before⟩") { editor.document.text }
    } finally {
        if (!popup.isDisposed) popup.cancel()
    }
    println("The glyph picker searched by spelling and wrapped the editor selection")
}

private suspend fun IdeFixture.checkTyping(editor: Editor) = withContext(Dispatchers.EDT) {
    val templates = TemplateSettings.getInstance()
    val main = checkNotNull(templates.getTemplate("hmain", "Hapanta"))
    val manager = TemplateManager.getInstance(project)
    replace(editor, "")
    manager.startTemplate(editor, main)
    manager.finishTemplate(editor)
    val expected = "⎕ Main _ ⇐\n    _ ← ⎕ std.io.console.Print \"Hello, Hapanta!\"\n    0"
    check(editor.document.text == expected) { "Expanded template: ${editor.document.text}" }
    val context = DataManager.getInstance().getDataContext(editor.contentComponent)
    fun type(text: String) = text.forEach { TypedAction.getInstance().actionPerformed(editor, it, context) }
    replace(editor, "")
    type("`[")
    check(editor.document.text == "←") { "Define chord inserted ${editor.document.text}" }
    type("`R")
    check(editor.document.text == "←⟨⟩" && editor.caretModel.offset == 2) { editor.document.text }
    type("` ")
    check(editor.document.text == "←⟨`⟩") { editor.document.text }
    replace(editor, "1‿2\n4‿8")
    val carets = editor.caretModel
    carets.primaryCaret.setSelection(4, 7)
    val first = checkNotNull(carets.addCaret(editor.offsetToVisualPosition(3)))
    first.setSelection(0, 3)
    type("`R")
    check(editor.document.text == "⟨1‿2⟩\n⟨4‿8⟩") { editor.document.text }
    carets.removeSecondaryCarets()
    replace(editor, "a + b")
    editor.selectionModel.setSelection(0, 5)
    type("``")
    check(editor.selectionModel.selectedText == "a + b") { editor.document.text }
    until { GlyphPicker.active(editor)?.isVisible == true }
    val popup = checkNotNull(GlyphPicker.active(editor))
    popup.cancel()
    check(GlyphPicker.active(editor) == null)
    check(editor.document.text == "a + b")
    editor.selectionModel.removeSelection()
    replace(editor, "a")
    type("`")
    editor.caretModel.moveToOffset(0)
    type("q")
    check(editor.document.text == "qa`") { "Caret move did not cancel the chord" }
    val settings = HapantaSettings.get(project)
    try {
        settings.copy(glyphLeader = false).save(project)
        replace(editor, "")
        type("`q")
        check(editor.document.text == "`q") { "Disabled glyph input changed the document" }
    } finally {
        settings.save(project)
    }
    println("Live templates, multi-caret glyphs, cancelled input and the leader preference passed")
}

private suspend fun IdeFixture.checkFormatting(editor: Editor) = withContext(Dispatchers.EDT) {
    replace(editor, "x ← 1\n\n\ny ← 2")
    WriteCommandAction.runWriteCommandAction(project) {
        CodeStyleManager.getInstance(project).reformat(psi(editor))
    }
    withTimeout(15_000) {
        while (editor.document.text != "x ← 1\n\ny ← 2\n") delay(100)
    }
    println("IDE Reformat Code applied the installed formatter to the unsaved buffer")
}

private suspend fun IdeFixture.checkNewFile() {
    val folder = checkNotNull(LocalFileSystem.getInstance().refreshAndFindFileByNioFile(directory))
    val test = withContext(Dispatchers.EDT) {
        val parent = checkNotNull(PsiManager.getInstance(project).findDirectory(folder))
        val template = FileTemplateManager.getInstance(project).getInternalTemplate("Hapanta Tests")
        val action = ActionManager.getInstance().getAction("Hapanta.NewFile") as NewSourceFile
        val file = checkNotNull(action.createFileFromTemplate("newmodule", template, parent))
        FileDocumentManager.getInstance().saveDocument(checkNotNull(file.viewProvider.document))
        file.virtualFile.toNioPath()
    }
    val body = Files.readString(test)
    check("⊨" in body && '\r' !in body) { body }
    val result = HapantaToolchain.command(project, directory, listOf("test", test.toString()))
    check("PASS" in HapantaToolchain.capture(result, 30_000).stdout)
    println("New File produced an LF test module that passed in the installed compiler")
}
