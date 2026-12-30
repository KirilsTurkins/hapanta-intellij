package org.hapanta.idea.smoke

import com.intellij.codeInsight.intention.IntentionManager
import com.intellij.codeInsight.lookup.Lookup
import com.intellij.modcommand.ActionContext
import com.intellij.modcommand.ModCommandExecutor
import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.readAction
import com.intellij.openapi.editor.Editor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.hapanta.idea.execution.HapantaCommand
import org.hapanta.idea.execution.contextTarget
import org.hapanta.idea.manifest.CorrectManifestSpelling
import org.hapanta.idea.manifest.ManifestNavigation

internal suspend fun IdeFixture.checkManifest() {
    val editor = open(directory.resolve("studio/package.hap"))
    val main = readAction {
        val file = psi(editor)
        val declaration = ManifestNavigation().resolve(file, file.text.indexOf("main.Main"))
        check(declaration?.containingFile?.name == "main.hap")
        val views = ManifestNavigation().resolve(file, file.text.indexOf("local/studio/views"))
        check(views?.containingFile?.virtualFile?.parent?.name == "views")
        checkNotNull(declaration.containingFile?.virtualFile).also {
            check(it.contextTarget(project, HapantaCommand.RUN) == directory.resolve("studio"))
        }
    }
    withContext(Dispatchers.EDT) {
        replace(editor, "⟨name: \"local/demo\", ⟩")
        check(main.contextTarget(project, HapantaCommand.RUN) == main.toNioPath())
        editor.caretModel.moveToOffset(editor.document.textLength - 1)
        val lookup = editor.completion("entry")
        check(lookup.items.none { it.lookupString == "name" })
        lookup.currentItem = lookup.items.first { it.lookupString == "entry" }
        lookup.finishLookup(Lookup.NORMAL_SELECT_CHAR)
        check(editor.document.text == "⟨name: \"local/demo\", entry: \"main.Main\"⟩") { editor.document.text }
        documents.commitDocument(editor.document)
        check(main.contextTarget(project, HapantaCommand.RUN) == directory.resolve("studio"))
        checkManifestCorrection(editor)
        val before = """⟨needs: ⟨dep: "local/studio/notThis"⟩, tests: "tests"⟩"""
        for (key in listOf(Lookup.NORMAL_SELECT_CHAR, Lookup.REPLACE_SELECT_CHAR)) {
            replace(editor, before)
            editor.caretModel.moveToOffset(before.indexOf("notThis"))
            val names = editor.completion("local/studio/views")
            names.currentItem = names.items.first { it.lookupString == "local/studio/views" }
            names.finishLookup(key)
            check(editor.document.text == before.replace("notThis", "views")) { editor.document.text }
        }
    }
    println("Manifest completion, typo correction, unsaved targets, module and package navigation passed")
}

private suspend fun IdeFixture.checkManifestCorrection(editor: Editor) {
    val typo = """⟨name: "local/demo", enrty: "main.Main"⟩"""
    replace(editor, typo)
    editor.caretModel.moveToOffset(typo.indexOf("main.Main"))
    val context = ActionContext.from(editor, psi(editor))
    val action = CorrectManifestSpelling()
    val heading = checkNotNull(action.getPresentation(context))
    check("entry" in heading.name())
    val actions = IntentionManager.getInstance().getAvailableIntentions(listOf("Hapanta"))
    check(actions.any { it.familyName == action.familyName })
    ModCommandExecutor.executeInteractively(context, action.familyName, editor) { action.perform(context) }
    withTimeout(10_000) {
        while (editor.document.text != typo.replace("enrty", "entry")) delay(100)
    }
}
