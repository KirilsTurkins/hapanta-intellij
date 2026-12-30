package org.hapanta.idea.smoke

import com.intellij.execution.Executor
import com.intellij.execution.RunManager
import com.intellij.execution.runners.ExecutionEnvironmentBuilder
import com.intellij.execution.runners.ProgramRunner
import com.intellij.execution.ui.RunContentDescriptor
import com.intellij.openapi.application.EDT
import com.intellij.openapi.project.Project
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.hapanta.idea.execution.HapantaConfigurationType
import org.hapanta.idea.execution.HapantaRunConfiguration
import org.hapanta.idea.execution.HapantaRunOptions
import java.nio.file.Path

/** Launch a checked configuration through IDEA's registered runner. */
internal class IdeRunner(private val project: Project) {
    suspend fun launch(
        path: Path,
        executor: Executor,
        configure: HapantaRunOptions.() -> Unit,
    ): RunContentDescriptor {
        val started = CompletableDeferred<RunContentDescriptor>()
        withContext(Dispatchers.EDT) {
            val runManager = RunManager.getInstance(project)
            val settings = runManager.createConfiguration(path.fileName.toString(), HapantaConfigurationType.factory)
            val configuration = settings.configuration as HapantaRunConfiguration
            configuration.settings.source = path.toString()
            configuration.settings.configure()
            configuration.checkConfiguration()
            val builder = ExecutionEnvironmentBuilder.create(executor, settings)
            val environment = builder.build(object : ProgramRunner.Callback {
                override fun processStarted(descriptor: RunContentDescriptor) {
                    started.complete(descriptor)
                }

                override fun processNotStarted(error: Throwable?) {
                    started.completeExceptionally(error ?: IllegalStateException("Could not start $path"))
                }
            })
            environment.runner.execute(environment)
        }
        return withTimeout(45_000) { started.await() }
    }
}
