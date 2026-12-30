package org.hapanta.idea.settings

import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer
import com.intellij.execution.ExecutionException
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.ConfigurationException
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.options.ShowSettingsUtil
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.EditorNotifications
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBTextArea
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.panel
import org.hapanta.idea.lsp.HapantaLsp
import org.hapanta.idea.toolchain.InstallationException
import org.hapanta.idea.toolchain.InstallationLocator
import org.hapanta.idea.toolchain.InstallationReport
import org.hapanta.idea.toolchain.LintWarning
import org.hapanta.idea.toolwindow.HapantaWindow
import javax.swing.JComponent

internal class HapantaConfigurable(private val project: Project) : SearchableConfigurable {
    private var form: Form? = null

    override fun getId() = "org.hapanta.idea.settings"
    override fun getDisplayName() = "Hapanta"
    override fun createComponent(): JComponent = Form(project).also { form = it }.panel
    override fun disposeUIResources() {
        form = null
    }

    override fun isModified() = form?.let { it.values() != HapantaSettings.get(project) } ?: false

    override fun reset() {
        form?.load(HapantaSettings.get(project))
    }

    override fun apply() {
        val settings = form?.values() ?: return
        val previous = HapantaSettings.get(project)
        if (settings.compiler.isNotBlank() && settings.compiler != previous.compiler) {
            try {
                InstallationLocator().find(settings.compiler)
            } catch (error: InstallationException) {
                throw ConfigurationException(error.message)
            }
        }
        settings.save(project)
        if (settings.compiler != previous.compiler) HapantaWindow.refresh(project)
        if (settings.compiler != previous.compiler || settings.languageServer != previous.languageServer) {
            HapantaLsp.restart(project)
            EditorNotifications.getInstance(project).updateAllNotifications()
        }
        DaemonCodeAnalyzer.getInstance(project).restart(this)
    }

    private class Form(private val project: Project) {
        private val compiler = TextFieldWithBrowseButton().apply {
            addBrowseFolderListener(project, FileChooserDescriptorFactory.singleFile().withTitle("Hapanta Compiler"))
        }
        private val server = JBCheckBox("Start the language server when a Hapanta source file opens")
        private val lint = JBCheckBox("Show linter findings for saved files")
        private val warnings = LintWarning.entries.associateWith { JBCheckBox("${it.name}  ${it.title}") }
        private val hints = JBCheckBox("Show inferred forms and array shapes beside bindings")
        private val leader = JBCheckBox("Use backtick to enter a glyph shortcut")
        private val status = JBTextArea().apply {
            isEditable = false
            isOpaque = false
            lineWrap = true
            wrapStyleWord = true
            rows = 2
        }

        val panel = panel {
            group("Toolchain") {
                row("Compiler:") {
                    cell(compiler).align(AlignX.FILL).resizableColumn()
                    button("Check Installation") { checkInstallation() }
                }.rowComment("Leave blank to use HAPANTA_EXECUTABLE, PATH or the default Hapanta 1 installation.")
                row { cell(status).align(AlignX.FILL) }
            }
            group("Code insight") {
                row { cell(server) }
                row { cell(lint) }
                row { cell(hints) }
            }
            group("Glyph input") {
                row { cell(leader) }
                    .rowComment("Type two backticks to search. Press backtick then Space to insert a literal backtick.")
            }
            collapsibleGroup("Lint warnings") {
                row { comment("Applies to editor warnings and Lint Current File. Errors always appear.") }
                for (box in warnings.values) row { cell(box) }
            }
        }

        fun values() = HapantaSettings(
            compiler.text.trim(), leader.isSelected, server.isSelected, lint.isSelected, hints.isSelected,
            warnings.filterValues { !it.isSelected }.keys,
        )

        fun load(settings: HapantaSettings) {
            compiler.text = settings.compiler
            server.isSelected = settings.languageServer
            lint.isSelected = settings.lint
            warnings.forEach { (rule, box) -> box.isSelected = rule !in settings.disabledWarnings }
            hints.isSelected = settings.typeHints
            leader.isSelected = settings.glyphLeader
            status.rows = 2
            status.text = try {
                "Detected  " + InstallationLocator().find(settings.compiler).compiler
            } catch (error: InstallationException) {
                error.message
            }
        }

        private fun checkInstallation() {
            val path = compiler.text.trim()
            val lines = mutableListOf<String>()
            val completed = ProgressManager.getInstance().runProcessWithProgressSynchronously(Runnable {
                try {
                    lines.addAll(InstallationReport.check(project, path))
                } catch (error: ExecutionException) {
                    lines.add(error.message.orEmpty())
                }
            }, "Checking Hapanta Installation", true, project)
            if (completed) {
                status.rows = lines.size.coerceAtLeast(2)
                status.text = lines.joinToString("\n")
                status.revalidate()
            }
        }
    }

    companion object {
        fun show(project: Project) =
            ShowSettingsUtil.getInstance().showSettingsDialog(project, HapantaConfigurable::class.java)
    }
}
