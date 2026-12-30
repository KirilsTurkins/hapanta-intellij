package org.hapanta.idea.navigation

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.editor.Document
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiManager
import com.intellij.usageView.UsageInfo
import com.intellij.usages.Usage
import com.intellij.usages.UsageInfo2UsageAdapter
import org.hapanta.idea.analysis.SourceText
import org.hapanta.idea.analysis.Span
import org.hapanta.idea.toolchain.HapantaToolchain

internal data class SearchResult(val usages: List<Usage>, val filesWithDiagnostics: Int)

/** Snapshot under read access, query the compiler outside the lock, then create navigable IDEA usages. */
internal class ProjectUsageSearch(
    private val project: Project,
    file: VirtualFile,
    document: Document,
    selection: Span,
) {
    private val references = ProjectReferences(project, file, document, selection)
    val name get() = references.name

    fun run(indicator: ProgressIndicator): SearchResult {
        val kit = HapantaToolchain.resolve(project)
        val report = references.sources.inspect(project, kit)
        val result = references.collect(kit, indicator, report)
        return ReadAction.nonBlocking<SearchResult> {
            check(result.isCurrent()) { "A source file changed during the search. Try again." }
            val usages = result.matches.flatMap { (source, match) ->
                indicator.checkCanceled()
                if (match.reads.isEmpty()) emptyList() else usages(source, match.reads)
            }
            SearchResult(usages, result.matches.values.count { it.hasDiagnostics })
        }.expireWith(project).executeSynchronously()
    }

    private fun usages(source: VirtualFile, reads: List<Occurrence>): List<Usage> {
        val psi = checkNotNull(PsiManager.getInstance(project).findFile(source))
        val text = SourceText(psi.text)
        return reads.map { site ->
            val span = site.spanIn(text)
            check(span != null && text.text.substring(span.start, span.end) == name) {
                "A reference in ${source.name} moved. Try again."
            }
            UsageInfo2UsageAdapter(UsageInfo(psi, span.start, span.end, false))
        }
    }
}
