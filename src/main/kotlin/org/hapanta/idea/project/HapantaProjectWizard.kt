package org.hapanta.idea.project

import com.intellij.ide.util.projectWizard.WizardContext
import com.intellij.ide.wizard.AbstractNewProjectWizardStep
import com.intellij.ide.wizard.NewProjectWizardBaseData.Companion.baseData
import com.intellij.ide.wizard.NewProjectWizardStep
import com.intellij.ide.wizard.language.LanguageGeneratorNewProjectWizard
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.Panel
import org.hapanta.idea.language.HapantaIcons
import org.hapanta.idea.settings.HapantaSettings
import org.hapanta.idea.toolchain.InstallationException
import org.hapanta.idea.toolchain.InstallationLocator
import java.nio.file.Path

internal class HapantaProjectWizard : LanguageGeneratorNewProjectWizard {
    override val name = "Hapanta"
    override val icon get() = HapantaIcons.file
    override fun isEnabled(context: WizardContext) = context.isCreatingNewProject
    override fun createStep(parent: NewProjectWizardStep): NewProjectWizardStep = Step(parent)

    private class Step(parent: NewProjectWizardStep) : AbstractNewProjectWizardStep(parent) {
        private val template = ComboBox(Starter.entries.toTypedArray())
        private val compiler = TextFieldWithBrowseButton().apply {
            addBrowseFolderListener(null, FileChooserDescriptorFactory.singleFile().withTitle("Hapanta Compiler"))
        }

        override fun setupUI(builder: Panel) {
            builder.row("Starter:") {
                cell(template).align(AlignX.FILL)
            }.rowComment("The Hapanta compiler creates the workspace, sources, tests and resources.")
            builder.row("Compiler:") {
                cell(compiler).align(AlignX.FILL).resizableColumn().validationOnApply {
                    if (template.selectedItem == Starter.EMPTY && compiler.text.isBlank()) return@validationOnApply null
                    try {
                        InstallationLocator().find(compiler.text)
                        null
                    } catch (problem: InstallationException) {
                        error(problem.message.orEmpty())
                    }
                }
            }.rowComment("Leave blank for automatic detection. You can create an empty project without the compiler.")
        }

        override fun setupProject(project: Project) {
            val data = checkNotNull(baseData)
            val root = Path.of(data.contentEntryPath)
            val starter = template.selectedItem as Starter
            HapantaSettings.get(project).copy(compiler = compiler.text.trim()).save(project)
            ProjectSetup.createModule(project, root, data.name, starter)
            if (starter != Starter.EMPTY) ProjectSetup.populate(project, root, starter)
        }
    }
}
