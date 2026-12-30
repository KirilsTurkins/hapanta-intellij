package org.hapanta.idea.analysis

import com.intellij.codeInsight.hints.declarative.HintFormat
import com.intellij.codeInsight.hints.declarative.InlayHintsProvider
import com.intellij.codeInsight.hints.declarative.InlayTreeSink
import com.intellij.codeInsight.hints.declarative.InlineInlayPosition
import com.intellij.codeInsight.hints.declarative.OwnBypassCollector
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbAware
import com.intellij.psi.PsiFile

internal class FormHints : InlayHintsProvider, DumbAware {
    override fun createCollector(file: PsiFile, editor: Editor) = Collector

    internal object Collector : OwnBypassCollector {
        override fun collectHintsForFile(file: PsiFile, sink: InlayTreeSink) {
            val result = file.getUserData(HapantaAnnotator.RESULT) ?: return
            if (file.viewProvider.document?.modificationStamp != result.key.stamp) return
            for (hint in result.analysis.hints) {
                val label = hint.form
                sink.addPresentation(
                    InlineInlayPosition(hint.offset, relatedToPrevious = true),
                    tooltip = "Inferred form  $label",
                    hintFormat = HintFormat.default,
                ) {
                    text("∷ " + if (label.length > 60) label.take(57) + "…" else label)
                }
            }
        }
    }
}
