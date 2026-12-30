package org.hapanta.idea.execution

import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory.singleDir
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory.singleFile
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory.singleFileOrDir
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import com.intellij.ui.DocumentAdapter
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.Panel
import com.intellij.ui.dsl.builder.Row
import com.intellij.ui.dsl.builder.panel
import org.hapanta.idea.execution.HapantaCommand.*
import javax.swing.JComponent
import javax.swing.event.DocumentEvent
import org.hapanta.idea.execution.HapantaRunOptions as Options

internal class HapantaRunEditor(project: Project) : SettingsEditor<HapantaRunConfiguration>() {
    private val fields = RunFields()
    private val choices = WorkspaceChoices(project, this, fields)
    private var loading = false
    private val command = fields.choice(Options::command, BuildHost.commands)
    private val source =
        fields.path(Options::source, "Select a Source, Package, Workspace or Release", singleFileOrDir())
    private val plan = fields.flag(Options::plan, "Preview the plan without executing it")
    private val allowRun = fields.flag(Options::allowRun, "Allow this target and its prerequisites to launch programs")
    private val testEntry = fields.flag(Options::testEntry, "Use the assertion test entry")
    private val debugBuild = fields.flag(Options::debugBuild, "Include debug checkpoints")
    private val unsigned = fields.flag(Options::allowUnsigned, "Allow an unsigned application for local development")
    private val conditional = mutableListOf<Pair<Row, CommandTarget.() -> Boolean>>()

    override fun createEditor(): JComponent {
        val form = panel {
            row("Command:") { cell(command) }
            field("Target:", source)
                .rowComment("Choose a .hap file, package directory, workspace.hap or application .hir.")
            field("Working directory:", fields.path(Options::cwd, "Working Directory", singleDir()))
                .rowComment("Defaults to the target directory. Relative paths here start at the project root.")
            field("Output file:", fields.text(Options::output)).showFor { output }
            row { cell(unsigned) }
                .rowComment("Use only with releases you trust. Keep signing and publication in the release workflow.")
                .showFor { release }
            row { cell(testEntry) }.showFor { canSelectTests }
            workspaceRows()
            programRows()
            compilerRows()
            archiveRows()
        }
        command.addActionListener { targetChanged() }
        choices.task.onEdit { targetChanged() }
        plan.addActionListener {
            if (plan.isSelected) allowRun.isSelected = false
            refresh()
        }
        allowRun.addActionListener { refresh() }
        testEntry.addActionListener { refresh() }
        debugBuild.addActionListener { refresh() }
        source.addDocumentListener(object : DocumentAdapter() {
            override fun textChanged(event: DocumentEvent) {
                choices.follow(source.text)
                targetChanged()
            }
        })
        refresh()
        return form
    }

    private fun Panel.programRows() {
        field("Program arguments:", fields.text(Options::arguments)).showFor { cmd.acceptsArguments }
        field("Launch grants:", fields.text(Options::grants))
            .rowComment("Separate grants with spaces. Quote the entire grant if the path contains spaces.")
            .showFor { grants }
        field("Standard input:", fields.path(Options::stdin, "Standard Input File", singleFile()))
            .showFor { cmd == RUN }
        row { cell(fields.flag(Options::stopOnEntry, "Stop on entry when debugging")) }.showFor { canDebug }
        row { cell(fields.flag(Options::beforeIr, "Include IR before optimization")) }.showFor { cmd == EXPLAIN }
        row { cell(fields.flag(Options::kernelIr, "Show kernel IR")) }.showFor { cmd == KERNELS }
        row { cell(fields.flag(Options::timings, "Print test timings")) }
            .showFor { !workspace && (cmd == TEST || cmd == INTEGRATION) }
        row { cell(debugBuild) }.showFor { canBuildDebug }
        field("Debug map:", fields.text(Options::debugMap)).showFor { this.debugBuild }
        if (BuildHost.windows) {
            field("Deployment:", fields.choice(Options::deployment, Deployment.entries.toTypedArray()))
                .showFor { deployment }
        }
        collapsibleGroup("Development profile and resources") {
            field("Deny roles:", fields.text(Options::denied))
                .rowComment("Package only. Omit development roles by name, separated by spaces.")
            field("Peer project:", fields.path(Options::peer, "Peer Project", singleDir()))
            field("Extra resources:", fields.text(Options::resources))
                .rowComment("Separate name=file pairs with spaces. Quote pairs containing spaces.")
        }.showFor { development }
    }

    private fun Panel.compilerRows() {
        collapsibleGroup("Compiler options") {
            field("Instruction set:", fields.choice(Options::instructions, BuildHost.instructions))
                .showFor { instructions }
            field("GPU diagnostics:", fields.choice(Options::gpu, GpuMode.entries.toTypedArray()))
                .rowComment("Trace reports device decisions. Probe tries eligible hardware paths.")
                .showFor { gpu }
            row { cell(fields.flag(Options::noOptimize, "Disable optimization")) }
        }.showFor { optimize }
    }

    private fun Panel.workspaceRows() {
        field("Target name:", choices.task).showFor { cmd == TASK }
        field("Profile:", choices.profile)
            .rowComment("Use dev, release, debug or a profile from workspace.hap.")
            .showFor { workspace && cmd != FETCH }
        field("Package:", choices.member).showFor { workspace && cmd != FETCH }
        row { cell(fields.flag(Options::dependents, "Include packages that depend on the selected package")) }
            .showFor { workspace && cmd != FETCH }
        field("Jobs:", fields.text(Options::jobs)).rowComment("Use auto or a number from 1 to 64.")
            .showFor { workspace && cmd.supportsPlan }
        row { cell(fields.flag(Options::keepGoing, "Continue independent steps after a failure")) }
            .showFor { workspace && cmd.supportsPlan }
        row { cell(plan) }.showFor { workspace && cmd.supportsPlan }
        row { cell(allowRun) }.showFor { cmd == TASK && !plan.isSelected }
        field("Target arguments:", fields.text(Options::taskArguments)).showFor { runningTask() }
        field("Target grants:", fields.text(Options::taskGrants)).showFor { runningTask() }
        row { cell(fields.flag(Options::offline, "Use only the local cache")) }.showFor { cmd == FETCH }
    }

    private fun Panel.archiveRows() {
        field("Version:", fields.text(Options::version))
            .rowComment("Required for source libraries. Applications default to version 1.")
            .showFor { cmd.producesArchive }
        field("Application ID:", fields.text(Options::applicationId))
            .rowComment("Defaults to the .hir filename without its extension. Pack creates an unsigned local release.")
            .showFor { cmd == PACK }
        row { cell(fields.flag(Options::projectRoles, "Require role names from the package’s development profile")) }
            .showFor { cmd == PACK }
        field("Required roles:", fields.text(Options::requiredRoles)).showFor { cmd == PACK }
        field("Optional roles:", fields.text(Options::optionalRoles))
            .rowComment("Use space-separated names without local grant settings.")
            .showFor { cmd == PACK }
        field("Resources:", fields.text(Options::archiveResources))
            .rowComment("Use name=file pairs separated by spaces.")
            .showFor { cmd == PACK }
        field("Notice files:", fields.text(Options::notices)).rowComment("Quote each path containing spaces.")
            .showFor { cmd == PACK }
        field("Private source map:", fields.text(Options::sourceMap))
            .rowComment("Optional .json path. Keep this file private.")
            .showFor { cmd == PACK }
    }

    private fun Panel.field(label: String, component: JComponent) = row(label) { cell(component).align(AlignX.FILL) }

    private fun Row.showFor(predicate: CommandTarget.() -> Boolean) {
        conditional.add(this to predicate)
    }

    private fun CommandTarget.runningTask() = cmd == TASK && !plan.isSelected && allowRun.isSelected

    private fun targetChanged() {
        if (loading) return
        allowRun.isSelected = false
        unsigned.isSelected = false
        refresh()
    }

    private fun refresh() {
        val cmd = command.selectedItem as? HapantaCommand ?: return
        val context = CommandTarget(cmd, source.text, testEntry.isSelected, debugBuild.isSelected)
        conditional.forEach { (row, predicate) -> row.visible(predicate(context)) }
    }

    override fun resetEditorFrom(config: HapantaRunConfiguration) {
        loading = true
        try {
            fields.reset(config.settings)
        } finally {
            loading = false
        }
        refresh()
    }

    override fun applyEditorTo(config: HapantaRunConfiguration) {
        fields.applyTo(config.settings)
        if (plan.isSelected || config.settings.command != TASK) config.settings.allowRun = false
        if (!config.settings.targetScope().release) config.settings.allowUnsigned = false
    }
}
