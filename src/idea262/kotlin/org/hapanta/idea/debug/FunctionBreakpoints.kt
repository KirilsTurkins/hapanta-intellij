package org.hapanta.idea.debug

import com.intellij.platform.dap.DapCommandProcessor
import com.intellij.platform.dap.DapEventConsumer
import org.eclipse.lsp4j.debug.FunctionBreakpoint
import org.eclipse.lsp4j.debug.OutputEventArguments
import org.eclipse.lsp4j.debug.SetFunctionBreakpointsArguments

/** Install equation breakpoints after the adapter compiles the program, before configurationDone. */
internal class FunctionBreakpoints(
    private val events: DapEventConsumer,
    private val commands: DapCommandProcessor,
    private val names: List<String>,
) : DapEventConsumer by events {
    override fun initialized() {
        val request = SetFunctionBreakpointsArguments().apply {
            breakpoints = names.map { FunctionBreakpoint().apply { name = it } }.toTypedArray()
        }
        commands.submitCommand {
            server.setFunctionBreakpoints(request).whenComplete { result, error ->
                if (error != null) {
                    warn(error.message ?: "Could not set function breakpoints.")
                } else {
                    result.breakpoints.forEachIndexed { index, breakpoint ->
                        if (!breakpoint.isVerified) {
                            val reason = breakpoint.message ?: "No executable equation"
                            warn("${names.getOrNull(index)}  $reason")
                        }
                    }
                }
            }
        }
        events.initialized()
    }

    private fun warn(message: String) {
        events.output(OutputEventArguments().apply {
            category = "console"
            output = "Hapanta breakpoint  $message\n"
        })
    }
}
