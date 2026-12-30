package org.hapanta.idea.debug

import com.intellij.execution.ExecutionResult
import com.intellij.execution.configurations.RunProfile
import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.openapi.project.Project
import com.intellij.platform.dap.DapLaunchArgumentsProvider
import com.intellij.platform.dap.DapStartRequest
import com.intellij.platform.dap.DebugAdapterDescriptor
import com.intellij.platform.dap.DebugAdapterId
import com.intellij.platform.dap.DebugAdapterSupportProvider
import com.intellij.platform.dap.LaunchRequestArguments
import com.intellij.platform.dap.connection.CommandLineDebugAdapterHandle
import org.hapanta.idea.execution.HapantaRunConfiguration
import org.hapanta.idea.toolchain.HapantaToolchain

internal object HapantaAdapterId : DebugAdapterId("hapanta", "Hapanta")

internal class HapantaDebugAdapter : DebugAdapterSupportProvider<HapantaAdapterId> {
    override val adapterId = HapantaAdapterId

    override fun createDebugAdapterDescriptor(project: Project) = HapantaDebugDescriptor(project)
}

internal abstract class HapantaDescriptor(protected val project: Project) : DebugAdapterDescriptor<HapantaAdapterId>() {
    override val id = HapantaAdapterId

    override suspend fun launchDebugAdapter(
        environment: ExecutionEnvironment,
        executionResult: ExecutionResult?,
        sessionId: String,
    ): CommandLineDebugAdapterHandle {
        val launch = (environment.runProfile as HapantaRunConfiguration).launch()
        return CommandLineDebugAdapterHandle(HapantaToolchain.command(project, launch.directory, listOf("dap")))
    }
}

internal class HapantaDebugArguments : DapLaunchArgumentsProvider {
    override fun isApplicable(executorId: String, profile: RunProfile) =
        executorId == DefaultDebugExecutor.EXECUTOR_ID && profile is HapantaRunConfiguration &&
                profile.settings.targetScope().canDebug

    override fun getLaunchArguments(project: Project, profile: RunProfile): LaunchRequestArguments {
        val arguments = (profile as HapantaRunConfiguration).debugArguments()
        return LaunchRequestArguments(HapantaAdapterId, DapStartRequest.Launch, arguments)
    }
}
