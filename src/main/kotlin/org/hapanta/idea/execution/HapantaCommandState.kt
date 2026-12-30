package org.hapanta.idea.execution

import com.intellij.execution.Executor
import com.intellij.execution.configurations.CommandLineState
import com.intellij.execution.configurations.RunConfiguration
import com.intellij.execution.process.OSProcessHandler
import com.intellij.execution.process.ProcessEvent
import com.intellij.execution.process.ProcessListener
import com.intellij.execution.process.ProcessTerminatedListener
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.execution.testframework.sm.SMTestRunnerConnectionUtil
import com.intellij.execution.ui.ConsoleView
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.vfs.LocalFileSystem
import org.hapanta.idea.lsp.SourceChanges
import org.hapanta.idea.testing.AssertionLocations
import org.hapanta.idea.testing.HapantaTestConsole
import org.hapanta.idea.toolchain.HapantaToolchain

internal class HapantaCommandState(environment: ExecutionEnvironment, private val launch: Launch) :
    CommandLineState(environment) {
    init {
        addConsoleFilters(HapantaConsoleFilter(launch.directory))
    }

    override fun createConsole(executor: Executor): ConsoleView? {
        if (launch.command != HapantaCommand.TEST || launch.workspace) return super.createConsole(executor)
        val locations = AssertionLocations(launch.target, launch.directory)
        val tests = HapantaTestConsole(environment.runProfile as RunConfiguration, executor, locations)
        tests.addStackTraceFilter(HapantaConsoleFilter(launch.directory))
        return SMTestRunnerConnectionUtil.createConsole(tests)
    }

    override fun startProcess(): OSProcessHandler {
        val project = environment.project
        val command = HapantaToolchain.command(project, launch.directory, launch.parameters())
        launch.input?.let { command.withInput(it.toFile()) }
        return OSProcessHandler(command).also { process ->
            ProcessTerminatedListener.attach(process, project)
            process.addProcessListener(object : ProcessListener {
                override fun processTerminated(event: ProcessEvent) {
                    if (event.exitCode == 0 && !project.isDisposed) refreshOutputs()
                }
            })
        }
    }

    private fun refreshOutputs() {
        val project = environment.project
        if (launch.command == HapantaCommand.FETCH) {
            // --locked may restore an excluded cache without touching workspace.lock.
            ApplicationManager.getApplication().invokeLater {
                if (!project.isDisposed) SourceChanges.dependenciesRestored(project)
            }
        } else if (launch.scope.output) {
            val map = when {
                launch.scope.debugBuild -> launch.native.debugMap
                launch.command == HapantaCommand.PACK -> launch.archive.sourceMap
                else -> null
            }
            val directories = listOfNotNull(launch.output?.parent ?: launch.directory, map?.parent).distinct()
            LocalFileSystem.getInstance().refreshNioFiles(directories, true, false, null)
        }
    }
}
