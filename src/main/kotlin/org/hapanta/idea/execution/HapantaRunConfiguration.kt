package org.hapanta.idea.execution

import com.intellij.execution.ExecutionException
import com.intellij.execution.Executor
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.ConfigurationTypeBase
import com.intellij.execution.configurations.ConfigurationTypeUtil
import com.intellij.execution.configurations.RunConfigurationBase
import com.intellij.execution.configurations.RunProfileState
import com.intellij.execution.configurations.RuntimeConfigurationError
import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.openapi.project.Project
import org.hapanta.idea.language.HapantaIcons
import org.hapanta.idea.settings.HapantaSettings
import org.hapanta.idea.toolchain.HapantaToolchain
import java.nio.file.Path

internal class HapantaConfigurationType : ConfigurationTypeBase(
    "HapantaApplication", "Hapanta", "Run, test, build or debug Hapanta code", HapantaIcons.file,
) {
    init {
        addFactory(object : ConfigurationFactory(this) {
            override fun getId() = "Hapanta"
            override fun getOptionsClass() = HapantaRunOptions::class.java
            override fun createTemplateConfiguration(project: Project) =
                HapantaRunConfiguration(project, this, "Hapanta")
        })
    }

    companion object {
        val factory: ConfigurationFactory
            get() = ConfigurationTypeUtil.findConfigurationType(HapantaConfigurationType::class.java)
                .configurationFactories.single()
    }
}

internal class HapantaRunConfiguration(project: Project, factory: ConfigurationFactory, name: String) :
    RunConfigurationBase<HapantaRunOptions>(project, factory, name) {
    val settings get() = options as HapantaRunOptions
    private val projectRoot get() = Path.of(project.basePath ?: System.getProperty("user.dir"))

    fun launch(): Launch {
        val launch = settings.resolve(projectRoot)
        return if (launch.command == HapantaCommand.LINT) {
            launch.copy(disabledWarnings = HapantaSettings.get(project).disabledWarnings)
        } else launch
    }

    fun matches(command: HapantaCommand, target: Path): Boolean = settings.command == command && try {
        settings.target(projectRoot) == target
    } catch (_: IllegalArgumentException) {
        false
    }

    fun debugArguments(): Map<String, Any> = try {
        launch().debugArguments()
    } catch (error: IllegalArgumentException) {
        throw ExecutionException(error.message, error)
    }

    override fun checkConfiguration() {
        try {
            val launch = launch()
            launch.validate()
            HapantaToolchain.command(project, launch.directory, launch.parameters())
        } catch (error: IllegalArgumentException) {
            throw RuntimeConfigurationError(error.message)
        } catch (error: ExecutionException) {
            throw RuntimeConfigurationError(error.message)
        }
    }

    override fun getConfigurationEditor() = HapantaRunEditor(project)

    override fun getState(executor: Executor, environment: ExecutionEnvironment): RunProfileState {
        if (executor.id == DefaultDebugExecutor.EXECUTOR_ID) {
            debugArguments()
            // IntelliJ's DAP runner owns both the adapter and the debuggee.
            return RunProfileState { _, _ -> null }
        }
        return HapantaCommandState(environment, launch())
    }
}
