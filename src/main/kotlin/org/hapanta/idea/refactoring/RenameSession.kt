package org.hapanta.idea.refactoring

import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.vfs.VirtualFile
import org.hapanta.idea.analysis.ReportReader
import org.hapanta.idea.analysis.SourceBindings
import org.hapanta.idea.analysis.SourceText
import org.hapanta.idea.analysis.Span
import org.hapanta.idea.navigation.ProjectReferences
import org.hapanta.idea.toolchain.HapantaToolchain
import org.hapanta.idea.toolchain.Installation
import java.nio.file.Path

/** Snapshot on the EDT. Check the original and the complete proposed project off the EDT. */
internal class RenameSession(
    private val project: Project,
    private val editor: Editor,
    private val file: VirtualFile,
    selection: Span,
) {
    private val references = ProjectReferences(project, file, editor.document, selection)
    private val sources = references.sources

    fun check(name: String, indicator: ProgressIndicator): RenamePlan {
        val kit = HapantaToolchain.resolve(project)
        val report = sources.inspect(project, kit)
        val result = references.collect(kit, indicator, report)
        val targets = editableDocuments(result)
        indicator.isIndeterminate = true
        indicator.text2 = "Checking references"
        val originals = targets.associate { it.path to it.text }
        val before = if (targets.size == 1) {
            mapOf(sources.path to ReportReader(sources.path, SourceText(sources.text.toString())).bindings(report))
        } else {
            bindings(kit, originals, indicator)
        }

        val edits = targets.associateWith { source ->
            BindingEdit.prepare(
                source.text, before.getValue(source.path), result.binding.key, references.name, name,
                result.matches.getValue(source.file).definesBinding,
            )
        }
        indicator.text2 = "Verifying the proposed rename"
        val previews = edits.entries.associate { (source, edit) -> source.path to edit.preview }
        val after = bindings(kit, previews, indicator)
        for ((source, edit) in edits) edit.verify(after.getValue(source.path))
        return RenamePlan(result, edits, references.name, name)
    }

    private fun editableDocuments(result: ProjectReferences.Result): List<RenameDocument> {
        val problem = result.matches.entries.firstOrNull { it.value.hasDiagnostics }
        require(problem == null) { "Resolve diagnostics in ${problem?.key?.name} before renaming this binding." }
        val files = result.matches.filterValues { it.definesBinding || it.reads.isNotEmpty() }
        require(files.values.count { it.definesBinding } == 1) {
            "The declaration must belong to one editable module in this project."
        }
        return ReadAction.nonBlocking<List<RenameDocument>> {
            check(result.isCurrent()) { "The source changed during search. Try again." }
            val index = ProjectFileIndex.getInstance(project)
            val manager = FileDocumentManager.getInstance()
            files.keys.map { target ->
                require(index.isInContent(target) && target.isWritable && target.canonicalFile == target) {
                    "Cannot rename a reference outside writable project sources (${target.name})."
                }
                val document = if (target == file) editor.document else manager.getDocument(target)
                require(document != null && document.isWritable) { "Cannot edit ${target.name}." }
                RenameDocument(target, document)
            }
        }.expireWith(project).executeSynchronously()
    }

    /** All affected documents are overlays in each batch, so callers see the same version of the declaration. */
    private fun bindings(
        kit: Installation,
        texts: Map<Path, String>,
        indicator: ProgressIndicator,
    ): Map<Path, SourceBindings> = buildMap {
        for (roots in texts.keys.chunked(ProjectReferences.BATCH_SIZE)) {
            indicator.checkCanceled()
            val json = sources.inspect(project, kit, replacements = texts, roots = roots)
            val readers = roots.map { path -> ReportReader(path, SourceText(texts.getValue(path))) }
            putAll(roots.zip(ReportReader.readBindings(json, readers)))
        }
    }

    fun apply(plan: RenamePlan) = !editor.isDisposed && !project.isDisposed && plan.apply(project)
}
