package org.hapanta.idea.smoke

import com.intellij.openapi.application.EDT
import com.intellij.openapi.command.undo.UndoManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.progress.EmptyProgressIndicator
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.vfs.LocalFileSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.hapanta.idea.analysis.Span
import org.hapanta.idea.refactoring.RenamePlan
import org.hapanta.idea.refactoring.RenamePreview
import org.hapanta.idea.refactoring.RenameSession
import java.nio.file.Files
import javax.swing.Timer

internal suspend fun IdeFixture.checkSharedRename() {
    val studio = directory.resolve("studio")
    val declaration = "Hourly ratio∷ℚ ⇐ 2 × ratio\nHourly n∷ℤ ⇐ 2 × n\n"
    val caller = "𠀀 ← here.readings.Hourly 21\n"
    val other = """
        ⍝ Convert a twenty-minute reading.
        Hourly n ← 3 × n

        ⍝ Compare two sampling intervals.
        halfHour ← here.readings.Hourly 12
        twentyMinutes ← Hourly 8

        "Both readings agree" ⊨
            halfHour = twentyMinutes
    """.trimIndent() + "\n"
    val owner = Files.writeString(studio.resolve("readings.hap"), declaration)
    val main = Files.writeString(studio.resolve("report.hap"), caller)
    val helper = Files.writeString(studio.resolve("comparison.hap"), other)
    val fs = LocalFileSystem.getInstance()
    checkNotNull(fs.refreshAndFindFileByNioFile(studio)).refresh(false, true)
    val editor = open(main)
    val start = caller.indexOf("Hourly")
    val session = withContext(Dispatchers.EDT) {
        RenameSession(project, editor, psi(editor).virtualFile, Span(start, start + "Hourly".length))
    }
    val plan = withContext(Dispatchers.IO) { session.check("PerHour", EmptyProgressIndicator()) }
    check(plan.shared && plan.definitions == 2 && plan.occurrences == 4 && plan.edits.size == 3)
    withContext(Dispatchers.EDT) {
        val editors = FileEditorManager.getInstance(project)
        val active = checkNotNull(editors.selectedEditor)
        check(!editors.isFileOpen(checkNotNull(fs.findFileByNioFile(helper))))
        showPreview(plan)
        val documents = plan.edits.keys.associate { it.path to it.document }
        check(documents.getValue(helper).text == other)
        check(session.apply(plan))
        check(documents.getValue(owner).text == declaration.replace("Hourly", "PerHour"))
        check(documents.getValue(main).text == caller.replace("Hourly", "PerHour"))
        check(documents.getValue(helper).text == other.replace(".Hourly", ".PerHour"))
        check(!session.apply(plan))
        UndoManager.getInstance(project).undo(active)
        check(documents.getValue(owner).text == declaration)
        check(documents.getValue(main).text == caller)
        check(documents.getValue(helper).text == other)
        editors.closeFile(psi(editor).virtualFile)
    }
    println("Shared rename preview, two overloads, unopened callers, spelling collisions and one Undo passed")
}

private fun IdeFixture.showPreview(plan: RenamePlan) {
    val dialog = RenamePreview(project, plan)
    val files = dialog.rootPane.child<ComboBox<*>>()
    check(files.itemCount == 3)
    files.selectedIndex = (0 until files.itemCount).single {
        "comparison.hap" in files.getItemAt(it).toString()
    }
    val timer = Timer(1400) {
        try {
            render(dialog.rootPane, "rename", 912, 514)
        } finally {
            dialog.doCancelAction()
        }
    }.apply { isRepeats = false }
    try {
        timer.start()
        check(!dialog.showAndGet())
    } finally {
        timer.stop()
        dialog.disposeIfNeeded()
    }
}
