package org.hapanta.idea.smoke

import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer
import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.readAction
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.vfs.LocalFileSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.hapanta.idea.analysis.ApplySourceEdit
import org.hapanta.idea.analysis.ConvertToLf
import org.hapanta.idea.analysis.HapantaAnnotator
import org.hapanta.idea.analysis.SourceEdits
import org.hapanta.idea.analysis.SourceText
import org.hapanta.idea.lsp.HapantaLsp
import org.hapanta.idea.settings.HapantaSettings
import java.nio.file.Files

internal suspend fun IdeFixture.checkInsight(editor: Editor) {
    val result = analysisOf(editor)
    val analysis = result.analysis
    check(analysis.hints.any { it.form == "ℤ[3]" }) { analysis }
    check(analysis.findings.map { it.code }.containsAll(listOf("H101", "H104"))) { analysis }
    withContext(Dispatchers.EDT) {
        withTimeout(15_000) {
            while (editor.inlayModel.getInlineElementsInRange(6, 6).isEmpty()) delay(100)
        }
        val warning = analysis.findings.single { it.code == "H101" }
        val edit = SourceEdits.forFinding(SourceText(editor.document.text), warning, analysis.parameters)
            .single { it.replacement == "_" }
        val action = ApplySourceEdit(edit, result.key.stamp)
        val file = psi(editor)
        check(action.isAvailable(project, editor, file))
        WriteCommandAction.runWriteCommandAction(project) { action.invoke(project, editor, file) }
        check("Double _ ⇐" in editor.document.text)
        check(!action.isAvailable(project, editor, file))
    }
    println("IDE linter, inferred shape inlay and compiler-confirmed parameter quick fix passed")
}

internal suspend fun IdeFixture.checkFallback(editor: Editor) {
    val settings = HapantaSettings.get(project)
    try {
        withContext(Dispatchers.EDT) {
            settings.copy(languageServer = false).save(project)
            HapantaLsp.restart(project).join()
            replace(editor, "value ← 𠀀xy + 2\n")
        }
        val result = analysisOf(editor)
        check(!result.key.serverRunning)
        val error = result.analysis.findings.single { it.error }
        check(error.code == "checking" && "unbound name" in error.message)
        check(editor.document.text.substring(error.span.start, error.span.end) == "𠀀xy")
    } finally {
        withContext(Dispatchers.EDT) {
            replace(editor, "value ← 2\n")
            settings.save(project)
            HapantaLsp.restart(project).join()
        }
    }
    println("Unsaved compiler diagnostics cover the complete Unicode name when LSP is disabled")
}

internal suspend fun IdeFixture.checkExample() {
    val path = directory.resolve("readings.hap")
    checkNotNull(javaClass.getResourceAsStream("readings.hap")).use { Files.copy(it, path) }
    val editor = open(path)
    val report = analysisOf(editor)
    check(report.analysis.findings.isEmpty()) { report }
    val counts = report.analysis.hints.single { it.form == "ℤ[3]" }
    withContext(Dispatchers.EDT) {
        withTimeout(15_000) {
            while (editor.inlayModel.getInlineElementsInRange(counts.offset, counts.offset).isEmpty()) delay(100)
        }
        editor.caretModel.moveToOffset(editor.document.textLength)
        render(editor.component, "editor", 724, 390)
    }
}

internal suspend fun IdeFixture.checkLineSeparators() {
    val file = Files.writeString(directory.resolve("crlf.hap"), "x ← 1\r\n")
    val editor = open(file)
    val result = analysisOf(editor)
    check(result.analysis.findings.any { it.code == "H003" }) { result }
    withContext(Dispatchers.EDT) {
        val action = ConvertToLf(result.key.stamp)
        check(action.isAvailable(project, editor, psi(editor)))
        action.invoke(project, editor, psi(editor))
    }
    check(Files.readString(file) == "x ← 1\n")
    println("Converted an on-disk CRLF diagnostic to LF")
}

internal suspend fun IdeFixture.checkDependencyUpdates() {
    val helper = Files.writeString(directory.resolve("measure.hap"), "inputs ⇐ 2‿3‿4\n")
    val imported = checkNotNull(LocalFileSystem.getInstance().refreshAndFindFileByNioFile(helper))
    val editor = open(Files.writeString(directory.resolve("display.hap"), "x ← here.measure.inputs\n"))
    val file = readAction { psi(editor) }
    val before = analysisOf(editor)
    check(before.analysis.hints.single().form == "ℤ[3]" && helper in before.analysis.dependencies) { before }
    Files.writeString(helper, "inputs ⇐ 3‿7\n")
    imported.refresh(false, false)
    withTimeout(30_000) {
        while (file.getUserData(HapantaAnnotator.RESULT)?.analysis?.hints?.singleOrNull()?.form != "ℤ[2]") {
            delay(100)
        }
    }
    val dependency = open(helper)
    val active = open(directory.resolve("display.hap"))
    withContext(Dispatchers.EDT) { replace(dependency, "inputs ⇐ 3‿7‿5‿8\n") }
    until { file.getUserData(HapantaAnnotator.RESULT)?.analysis?.hints?.singleOrNull()?.form == "ℤ[4]" }
    withContext(Dispatchers.EDT) { replace(dependency, "inputs ⇐ 3‿7‿5‿8‿1\n") }
    until { file.getUserData(HapantaAnnotator.RESULT)?.analysis?.hints?.singleOrNull()?.form == "ℤ[5]" }
    check(Files.readString(helper) == "inputs ⇐ 3‿7\n")
    println("Inferred shapes followed saved and unsaved dependency changes without editing the caller")
    val settings = HapantaSettings.get(project)
    withContext(Dispatchers.EDT) {
        val analyzer = DaemonCodeAnalyzer.getInstance(project)
        try {
            settings.copy(compiler = directory.resolve("missing-compiler").toString()).save(project)
            analyzer.restart(file, this@checkDependencyUpdates)
            withTimeout(15_000) {
                while (file.getUserData(HapantaAnnotator.RESULT)?.analysis?.hints?.isEmpty() != true ||
                    active.inlayModel.getInlineElementsInRange(1, 1).isNotEmpty()
                ) delay(100)
            }
        } finally {
            settings.save(project)
            analyzer.restart(file, this@checkDependencyUpdates)
        }
    }
    println("Making the compiler unavailable removed stale hints")
}
