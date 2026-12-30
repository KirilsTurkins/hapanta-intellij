package org.hapanta.idea.execution

import com.intellij.execution.RunManager
import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.execution.executors.DefaultRunExecutor
import com.intellij.execution.runners.ExecutionUtil
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import java.nio.file.Path

internal object HapantaLauncher {
    fun start(
        project: Project,
        command: HapantaCommand,
        target: Path,
        debug: Boolean = false,
        options: WorkspaceOptions = WorkspaceOptions(),
    ) {
        FileDocumentManager.getInstance().saveAllDocuments()
        val manager = RunManager.getInstance(project)
        val saved = if (command == HapantaCommand.RUN) {
            manager.getConfigurationSettingsList(HapantaConfigurationType::class.java)
                .sortedByDescending { it == manager.selectedConfiguration }
                .firstOrNull { (it.configuration as? HapantaRunConfiguration)?.matches(command, target) == true }
        } else null

        val settings = saved ?: run {
            val name = when {
                command == HapantaCommand.TASK -> options.task
                target.fileName.toString() == SourceTargets.WORKSPACE -> "${command.label} ${target.parent.fileName}"
                else -> "${command.label} ${target.fileName}"
            }
            val title = if (options.plan) "Plan $name" else name
            val configuration = manager.createConfiguration(title, HapantaConfigurationType.factory)
            val state = (configuration.configuration as HapantaRunConfiguration).settings
            state.source = target.toString()
            state.command = command
            state.setWorkspace(options)
            manager.setTemporaryConfiguration(configuration)
            configuration
        }
        val executor = if (debug) {
            DefaultDebugExecutor.getDebugExecutorInstance()
        } else {
            DefaultRunExecutor.getRunExecutorInstance()
        }
        ExecutionUtil.runConfiguration(settings, executor)
    }
}
