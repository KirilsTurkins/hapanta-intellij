package org.hapanta.idea.analysis

import com.intellij.codeInsight.hints.declarative.DeclarativeInlayHintsSettings
import com.intellij.codeInsight.hints.declarative.impl.DeclarativeInlayHintsPassFactory
import com.intellij.lang.annotation.AnnotationHolder
import com.intellij.lang.annotation.ExternalAnnotator
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.EditorFactory
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.util.Key
import com.intellij.openapi.util.TextRange
import com.intellij.platform.lsp.api.LspClientManager
import com.intellij.platform.lsp.api.LspServerState
import com.intellij.psi.PsiFile
import org.hapanta.idea.language.isHapantaSource
import org.hapanta.idea.lsp.HapantaLsp
import org.hapanta.idea.settings.HapantaSettings
import org.hapanta.idea.toolchain.HapantaToolchain

/**
 * The read action only snapshots documents. Compiler and linter processes run on
 * the platform's cancellable external annotation pass, outside the read lock.
 */
internal class HapantaAnnotator : ExternalAnnotator<AnalysisRequest, AnalysisResult>(), DumbAware {
    override fun collectInformation(file: PsiFile, editor: Editor, hasErrors: Boolean): AnalysisRequest? {
        val virtual = file.virtualFile ?: return null
        val project = file.project
        if (!virtual.isHapantaSource() || !file.isPhysical || !HapantaToolchain.isTrusted(project)) return null
        val settings = HapantaSettings.get(project)
        val document = editor.document
        if (document.textLength > InspectionSnapshot.MAX_SOURCE_BYTES) return null
        val sources = OpenSources.capture(project, virtual, document)
        val hints = settings.typeHints &&
                DeclarativeInlayHintsSettings.getInstance().isProviderEnabled("hapanta.forms") != false
        val running = settings.languageServer && LspClientManager.getInstance(project)
            .getClients(HapantaLsp::class.java).any { it.state == LspServerState.Running }
        val key = AnalysisKey(sources.path, sources.stamp, sources.saved, settings, hints, running, sources.overlays)
        val cached = file.getUserData(RESULT)?.takeIf { it.reusable && it.key == key }
        return AnalysisRequest(project, key, sources, cached)
    }

    override fun doAnnotate(request: AnalysisRequest) = SourceInspection.analyze(request)

    override fun apply(file: PsiFile, result: AnalysisResult, holder: AnnotationHolder) {
        val document = file.viewProvider.document ?: return
        if (document.modificationStamp != result.key.stamp || file.virtualFile?.toNioPath() != result.key.path ||
            HapantaSettings.get(file.project) != result.key.settings
        ) return
        val previous = file.getUserData(RESULT)
        file.putUserData(RESULT, result)
        if (previous?.analysis?.hints.orEmpty() != result.analysis.hints) {
            val project = file.project
            ApplicationManager.getApplication().invokeLater {
                if (!project.isDisposed && document.modificationStamp == result.key.stamp) {
                    for (editor in EditorFactory.getInstance().getEditors(document, project)) {
                        DeclarativeInlayHintsPassFactory.scheduleRecompute(editor, project)
                    }
                }
            }
        }
        if (result.analysis.findings.isEmpty()) return
        val source = SourceText(document.text)
        for (finding in result.analysis.findings) {
            val severity = if (finding.error) HighlightSeverity.ERROR else HighlightSeverity.WARNING
            val annotation = holder.newAnnotation(severity, "[${finding.code}] ${finding.message}")
                .range(TextRange(finding.span.start, finding.span.end))
            if (finding.span.start == finding.span.end) annotation.afterEndOfLine()
            if (finding.code == "H003") annotation.withFix(ConvertToLf(result.key.stamp))
            if (finding.code == "H105" || finding.code == "H106") {
                annotation.withFix(RenameTestTitle(finding.span, result.key.stamp))
            }
            for (edit in SourceEdits.forFinding(source, finding, result.analysis.parameters)) {
                annotation.withFix(ApplySourceEdit(edit, result.key.stamp))
            }
            annotation.create()
        }
    }

    companion object {
        val RESULT = Key.create<AnalysisResult>("hapanta.sourceAnalysis")
    }
}
