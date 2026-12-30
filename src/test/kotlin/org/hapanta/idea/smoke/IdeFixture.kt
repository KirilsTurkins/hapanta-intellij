package org.hapanta.idea.smoke

import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.readAction
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.TextEditor
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.hapanta.idea.analysis.HapantaAnnotator
import java.nio.file.Files
import java.nio.file.Path

/** One trusted scratch project per IDE run. Production code never installs this fixture. */
internal class IdeFixture(val project: Project, val directory: Path, screenshots: Path) {
    val render = Screenshots(Files.createDirectories(screenshots))
    val documents = PsiDocumentManager.getInstance(project)

    suspend fun open(path: Path): Editor {
        val source = checkNotNull(LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path))
        return withContext(Dispatchers.EDT) {
            FileEditorManager.getInstance(project).openAndSelect<TextEditor>(source).editor
        }
    }

    fun psi(editor: Editor): PsiFile = checkNotNull(documents.getPsiFile(editor.document))

    suspend fun analysisOf(editor: Editor) = withTimeout(30_000) {
        val file = readAction { psi(editor) }
        while (file.getUserData(HapantaAnnotator.RESULT)?.key?.stamp != editor.document.modificationStamp) delay(100)
        checkNotNull(file.getUserData(HapantaAnnotator.RESULT))
    }

    fun replace(editor: Editor, text: String) {
        WriteCommandAction.runWriteCommandAction(project) {
            editor.document.setText(text)
            editor.caretModel.moveToOffset(text.length)
            documents.commitDocument(editor.document)
        }
    }
}

/** IDEA may select a tab before replacing its loading placeholder with the requested editor. */
internal suspend inline fun <reified T : FileEditor> FileEditorManager.openAndSelect(file: VirtualFile): T {
    requestOpenFile(file)
    until { selectedFiles.firstOrNull() == file && getSelectedEditor(file) is T }
    return getSelectedEditor(file) as T
}
