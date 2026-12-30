package org.hapanta.idea.smoke

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.readAction
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.progress.EmptyProgressIndicator
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.usages.UsageInfo2UsageAdapter
import com.intellij.usages.UsageViewManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.hapanta.idea.analysis.Span
import org.hapanta.idea.language.nameAtCaret
import org.hapanta.idea.navigation.FindProjectUsages
import org.hapanta.idea.navigation.ProjectUsageSearch
import java.nio.file.Files

internal suspend fun IdeFixture.checkProjectUsages() {
    val studio = directory.resolve("studio")
    val name = "∆Scale"
    val caller = "𠀀 ← here.meter.$name 21\n"
    val path = Files.writeString(studio.resolve("caller.hap"), caller)
    Files.writeString(studio.resolve("other.hap"), "$name x ⇐ 3 × x\nother ← $name 2\n")
    val source = Files.writeString(studio.resolve("meter.hap"), "Old x ⇐ x\n")
    val fs = LocalFileSystem.getInstance()
    checkNotNull(fs.refreshAndFindFileByNioFile(studio)).refresh(false, true)
    val target = checkNotNull(fs.findFileByNioFile(path))
    val editor = open(source)
    val editors = FileEditorManager.getInstance(project)
    val search = withContext(Dispatchers.EDT) {
        replace(editor, "$name x ⇐ 2 × x\n")
        editor.caretModel.moveToOffset(name.length)
        val file = psi(editor)
        val range = checkNotNull(file.nameAtCaret(editor)).textRange
        ProjectUsageSearch(project, file.virtualFile, editor.document, Span(range.startOffset, range.endOffset))
    }
    val result = withContext(Dispatchers.IO) { search.run(EmptyProgressIndicator()) }
    check(result.filesWithDiagnostics == 0) { result }
    readAction {
        check(!editors.isFileOpen(target))
        val usage = result.usages.single() as UsageInfo2UsageAdapter
        check(usage.file == target && usage.navigationOffset == caller.indexOf(name)) { usage }
    }
    withContext(Dispatchers.EDT) {
        val action = ActionManager.getInstance().getAction("Hapanta.FindProjectUsages") as FindProjectUsages
        action.show(project, name, result)
        val manager = UsageViewManager.getInstance(project)
        until { manager.selectedUsageView?.usagesCount == 1 }
        val view = checkNotNull(manager.selectedUsageView)
        view.usages.single().navigate(true)
        until { editors.selectedFiles.firstOrNull() == target }
        check(editors.selectedTextEditor?.caretModel?.offset == caller.indexOf(name))
        view.close()
        editors.closeFile(target)
        editors.closeFile(psi(editor).virtualFile)
    }
    println("Project usages found the unopened caller of an unsaved equation and excluded a second binding")
}
