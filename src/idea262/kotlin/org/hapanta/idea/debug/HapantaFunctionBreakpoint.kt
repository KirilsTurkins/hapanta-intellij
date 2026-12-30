package org.hapanta.idea.debug

import com.intellij.icons.AllIcons
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.xdebugger.XDebuggerManager
import com.intellij.xdebugger.breakpoints.XBreakpoint
import com.intellij.xdebugger.breakpoints.XBreakpointProperties
import com.intellij.xdebugger.breakpoints.XBreakpointType
import java.util.EnumSet
import javax.swing.JComponent

internal class FunctionProperties : XBreakpointProperties<FunctionProperties>() {
    var name: String = ""

    override fun getState() = this
    override fun loadState(state: FunctionProperties) {
        name = state.name
    }
}

/** IDEA 2026.2 needs a breakpoint type for the names sent when a session starts. */
internal class HapantaFunctionBreakpoint : XBreakpointType<XBreakpoint<FunctionProperties>, FunctionProperties>(
    "hapanta-function", "Hapanta function breakpoints",
) {
    override fun createProperties() = FunctionProperties()
    override fun getDisplayText(breakpoint: XBreakpoint<FunctionProperties>) = breakpoint.properties?.name.orEmpty()
    override fun getEnabledIcon() = AllIcons.Debugger.Db_method_breakpoint
    override fun getDisabledIcon() = AllIcons.Debugger.Db_disabled_method_breakpoint
    override fun getVisibleStandardPanels(): EnumSet<StandardPanels> = EnumSet.noneOf(StandardPanels::class.java)
    override fun isAddBreakpointButtonVisible() = true

    override fun addBreakpoint(project: Project, parentComponent: JComponent): XBreakpoint<FunctionProperties>? {
        val name = Messages.showInputDialog(
            parentComponent,
            "Equation name, for example Hourly or readings.Hourly",
            "Hapanta Function Breakpoint",
            null,
        )?.trim()?.takeIf(String::isNotEmpty) ?: return null
        val properties = createProperties().apply { this.name = name }
        return XDebuggerManager.getInstance(project).breakpointManager.addBreakpoint(this, properties)
    }
}
