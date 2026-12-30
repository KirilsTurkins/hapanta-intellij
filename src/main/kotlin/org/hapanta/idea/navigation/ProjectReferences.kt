package org.hapanta.idea.navigation

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.editor.Document
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.util.indexing.FileBasedIndex
import org.hapanta.idea.analysis.OpenSources
import org.hapanta.idea.analysis.SourceText
import org.hapanta.idea.analysis.Span
import org.hapanta.idea.language.isProgramSource
import org.hapanta.idea.toolchain.Installation

/** The same index and compiler check back both project usages and rename. */
internal class ProjectReferences(
    private val project: Project,
    private val file: VirtualFile,
    private val document: Document,
    private val selection: Span,
) {
    val sources = OpenSources.capture(project, file, document)
    val name = sources.text.subSequence(selection.start, selection.end).toString()

    class Result(
        val binding: BindingSearch,
        val matches: Map<VirtualFile, FileMatches>,
        private val versions: Map<VirtualFile, Long>,
        private val origin: ProjectReferences,
    ) {
        fun isCurrent() = origin.isCurrent() && versions.all { (file, stamp) ->
            file.isValid && file.modificationStamp == stamp
        }
    }

    private fun isCurrent() = sources.isCurrent(project, file, document)

    fun collect(kit: Installation, indicator: ProgressIndicator, report: String): Result {
        val target = BindingSearch.select(report, SourceText(sources.text.toString()), selection)
        val matches = linkedMapOf(file to target.origin)
        val candidates = if (target.shared) candidates() else emptyMap()

        // Each document produces a full inspection report. Bound the number retained per process.
        indicator.isIndeterminate = false
        for (batch in candidates.keys.chunked(BATCH_SIZE)) {
            indicator.checkCanceled()
            indicator.text2 = batch.first().name
            indicator.fraction = (matches.size - 1).toDouble() / candidates.size
            val json = sources.inspect(project, kit, roots = batch.map { it.toNioPath() })
            matches.putAll(batch.zip(target.matches(json, batch.size)))
        }
        return Result(target, matches, candidates, this)
    }

    private fun candidates() = ReadAction.nonBlocking<Map<VirtualFile, Long>> {
        val scope = GlobalSearchScope.projectScope(project)
        val files = FileBasedIndex.getInstance().getContainingFiles(IdentifierIndex.ID_KEY, name, scope)
        files.asSequence().filter { it != file && it.isProgramSource() }.sortedBy { it.path }
            .associateWith { it.modificationStamp }
    }.inSmartMode(project).expireWith(project).executeSynchronously()

    companion object {
        const val BATCH_SIZE = 8
    }
}
