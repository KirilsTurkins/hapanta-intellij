package org.hapanta.idea.manifest

import com.intellij.modcommand.ActionContext
import com.intellij.modcommand.ModCommand
import com.intellij.modcommand.ModCommandAction
import com.intellij.modcommand.Presentation
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.util.TextRange

internal class CorrectManifestSpelling : ModCommandAction, DumbAware {
    override fun getFamilyName() = "Correct Hapanta manifest spelling"

    private fun correction(context: ActionContext) =
        context.file().manifest()?.let { ManifestCorrection.find(it, context.offset()) }

    override fun getPresentation(context: ActionContext): Presentation? {
        val edit = correction(context) ?: return null
        return Presentation.of("Change ‘${edit.original}’ to ‘${edit.replacement}’")
            .withHighlighting(TextRange.from(edit.offset, edit.original.length))
    }

    override fun perform(context: ActionContext): ModCommand {
        val edit = correction(context) ?: return ModCommand.nop()
        return ModCommand.psiUpdate(context) { updater ->
            updater.document.replaceString(edit.offset, edit.offset + edit.original.length, edit.replacement)
        }
    }
}
