package org.hapanta.idea.refactoring

import com.intellij.openapi.command.UndoConfirmationPolicy
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Document
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import org.hapanta.idea.navigation.ProjectReferences

internal class RenameDocument(val file: VirtualFile, val document: Document) {
    val path = file.toNioPath()
    val text = document.text
    private val stamp = document.modificationStamp

    fun isCurrent() = file.isValid && file.isWritable && file.toNioPath() == path &&
        document.isWritable && stamp == document.modificationStamp
}

internal class RenamePlan(
    private val result: ProjectReferences.Result,
    val edits: Map<RenameDocument, BindingEdit>,
    oldName: String,
    private val name: String,
) {
    val title = "Rename $oldName to $name"
    val shared get() = result.binding.shared
    val definitions = edits.values.sumOf { it.definitions }
    val occurrences = edits.values.sumOf { it.occurrences.size }

    fun apply(project: Project): Boolean {
        val command = WriteCommandAction.writeCommandAction(project).withName(title)
        if (edits.size > 1) {
            command.withGlobalUndo().withUndoConfirmationPolicy(UndoConfirmationPolicy.DO_NOT_REQUEST_CONFIRMATION)
        }
        return command.compute<Boolean, RuntimeException> {
            // Validate every document before the first edit, including after a long preview.
            if (!result.isCurrent() || edits.keys.any { !it.isCurrent() }) return@compute false
            for ((source, edit) in edits) {
                for (span in edit.occurrences.asReversed()) source.document.replaceString(span.start, span.end, name)
            }
            true
        }
    }
}
