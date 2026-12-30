package org.hapanta.idea.debug

import com.intellij.execution.ExecutionResult
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.openapi.project.Project
import com.intellij.platform.dap.DapBreakpointsDescription
import com.intellij.platform.dap.DapClient
import com.intellij.platform.dap.DapCommandProcessor
import com.intellij.platform.dap.DapEventConsumer
import com.intellij.xdebugger.XDebuggerManager
import kotlinx.coroutines.CoroutineScope

internal class HapantaDebugDescriptor(project: Project) : HapantaDescriptor(project) {
    override val breakpointsDescription = DapBreakpointsDescription(
        HapantaLineBreakpoint::class.java, HiddenExceptions::class.java,
    )

    override fun createInitializeParams() = super.createInitializeParams().apply { adapterID = "hapanta" }

    override fun createClient(
        eventConsumer: DapEventConsumer,
        environment: ExecutionEnvironment,
        executionResult: ExecutionResult?,
        commandProcessor: DapCommandProcessor,
        sessionScope: CoroutineScope,
    ): DapClient {
        val manager = XDebuggerManager.getInstance(project).breakpointManager
        val names = manager.getBreakpoints(HapantaFunctionBreakpoint::class.java)
            .filter { it.isEnabled }
            .mapNotNull { it.properties?.name }
            .distinct()
        val events = if (names.isEmpty()) eventConsumer else {
            FunctionBreakpoints(eventConsumer, commandProcessor, names)
        }
        return super.createClient(events, environment, executionResult, commandProcessor, sessionScope)
    }
}
