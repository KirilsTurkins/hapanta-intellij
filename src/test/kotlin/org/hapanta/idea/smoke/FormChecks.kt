package org.hapanta.idea.smoke

import com.intellij.openapi.application.EDT
import com.intellij.openapi.util.Disposer
import com.intellij.ui.components.JBTextArea
import com.intellij.util.ui.UIUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.hapanta.idea.editor.CodeFonts
import org.hapanta.idea.execution.HapantaCommand
import org.hapanta.idea.execution.HapantaConfigurationType
import org.hapanta.idea.execution.HapantaRunConfiguration
import org.hapanta.idea.execution.SuggestedName
import org.hapanta.idea.glyphs.GlyphCatalog
import org.hapanta.idea.settings.HapantaConfigurable
import javax.swing.JButton

internal suspend fun IdeFixture.checkForms() = withContext(Dispatchers.EDT) {
    for (glyph in GlyphCatalog.entries) {
        val font = CodeFonts.forText(glyph.spelling, 14)
        check(font.canDisplayUpTo(glyph.spelling) == -1) { "Missing ${glyph.spelling} in ${font.name}" }
    }
    println("The plugin can render all ${GlyphCatalog.entries.size} glyph spellings on this IDE")
    val settings = HapantaConfigurable(project)
    try {
        val component = settings.createComponent()
        settings.reset()
        check(!settings.isModified)
        render(component, "settings", 770)
        UIUtil.findComponentsOfType(component, JButton::class.java)
            .single { it.text == "Check Installation" }.doClick()
        val report = component.child<JBTextArea>().text
        check(report.lineSequence().count { "Hapanta 1" in it } >= 5) { report }
        check("logical CPUs" in report && !settings.isModified) { report }
        render(component, "installation", 770)
    } finally {
        settings.disposeUIResources()
    }
    checkRunEditor()
    println("Settings, installation status, run editor and configuration options passed")
}

private suspend fun IdeFixture.checkRunEditor() {
    val factory = HapantaConfigurationType.factory
    val run = factory.createTemplateConfiguration(project) as HapantaRunConfiguration
    val editor = run.configurationEditor
    try {
        val component = editor.component
        run.settings.source = "studio"
        editor.resetFrom(run)
        render(component, "program", 730)
        run.settings.source = "studio/workspace.hap"
        run.settings.command = HapantaCommand.TASK
        run.settings.task = "build-debug"
        editor.resetFrom(run)
        val choices = UIUtil.findComponentsOfType(component, SuggestedName::class.java)
        fun options(field: SuggestedName) = (0 until field.itemCount).map(field::getItemAt)
        until { choices.any { "build-debug" in options(it) } }
        val task = choices.single { "check-views" in options(it) }
        check(choices.any { "local/studio/views" in options(it) })
        check(choices.any { "debug" in options(it) })
        render(component, "target", 730)
        editor.applyTo(run)
        check(run.launch().parameters().takeLast(2) == listOf("--target", "build-debug"))
        run.settings.allowRun = true
        editor.resetFrom(run)
        editor.applyTo(run)
        check("--allow-run" in run.launch().parameters())
        task.selectedItem = "check-views"
        editor.applyTo(run)
        check(run.settings.task == "check-views" && !run.settings.allowRun)
        task.editor.item = "typed-task"
        editor.applyTo(run)
        check(run.settings.task == "typed-task")
        with(run.settings) {
            command = HapantaCommand.PACK
            source = "studio"
            output = "Studio.hir"
            version = "1.0"
            applicationId = "org.hapanta.studio"
            projectRoles = true
            notices = "\"Third Party.txt\""
        }
        editor.resetFrom(run)
        render(component, "pack", 730)
        val saved = factory.createTemplateConfiguration(project) as HapantaRunConfiguration
        editor.applyTo(saved)
        saved.checkConfiguration()
        check(saved.launch().parameters().takeLast(3) == listOf("--project-roles", "--notice", "Third Party.txt"))
        with(run.settings) {
            command = HapantaCommand.RUN
            source = "Studio.hir"
            allowUnsigned = true
            grants = "stdout"
        }
        editor.resetFrom(run)
        render(component, "release-run", 730)
        editor.applyTo(saved)
        check(saved.launch().parameters().takeLast(3) == listOf("--grant", "stdout", "--allow-unsigned"))
        with(run.settings) {
            command = HapantaCommand.BUILD
            source = "studio"
            testEntry = true
            output = "tests.exe"
        }
        editor.resetFrom(run)
        render(component, "test-build", 730)
        editor.applyTo(saved)
        check(!saved.settings.allowUnsigned)
        check(saved.launch().parameters().drop(4) == listOf("--tests"))
    } finally {
        Disposer.dispose(editor)
    }
}
