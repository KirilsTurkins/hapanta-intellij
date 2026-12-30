package org.hapanta.idea.debug

import com.intellij.openapi.project.Project
import com.intellij.platform.dap.DapBreakpointsDescription
import com.intellij.platform.dap.xdebugger.DapFunctionBreakpointType
import java.util.EnumSet

internal class HapantaDebugDescriptor(project: Project) : HapantaDescriptor(project) {
    override val breakpointsDescription = DapBreakpointsDescription(
        HapantaLineBreakpoint::class.java, HiddenExceptions::class.java, HapantaFunctionBreakpoint::class.java,
    )
}

/** From IDEA 2026.3 the platform synchronizes function breakpoints with the adapter. */
internal class HapantaFunctionBreakpoint : DapFunctionBreakpointType(
    "hapanta-function", "Hapanta function breakpoints",
) {
    override fun getVisibleStandardPanels(): EnumSet<StandardPanels> = EnumSet.noneOf(StandardPanels::class.java)
}
