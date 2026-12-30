package org.hapanta.idea.debug

import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.xdebugger.breakpoints.XBreakpoint
import com.intellij.xdebugger.breakpoints.XBreakpointProperties
import com.intellij.xdebugger.breakpoints.XBreakpointType
import com.intellij.xdebugger.breakpoints.XLineBreakpointType
import org.hapanta.idea.language.isProgramSource
import java.util.EnumSet

internal class HapantaBreakpointProperties : XBreakpointProperties<HapantaBreakpointProperties>() {
    override fun getState() = this
    override fun loadState(state: HapantaBreakpointProperties) = Unit
}

internal class HapantaLineBreakpoint : XLineBreakpointType<HapantaBreakpointProperties>(
    "hapanta-line", "Hapanta line breakpoints",
) {
    override fun canPutAt(file: VirtualFile, line: Int, project: Project): Boolean {
        if (!file.isProgramSource()) return false
        val document = FileDocumentManager.getInstance().getDocument(file) ?: return false
        if (line !in 0 until document.lineCount) return false
        val start = document.getLineStartOffset(line)
        val code = document.charsSequence.subSequence(start, document.getLineEndOffset(line)).trimStart()
        return code.isNotEmpty() && !code.startsWith("⍝")
    }

    override fun getVisibleStandardPanels(): EnumSet<StandardPanels> = EnumSet.noneOf(StandardPanels::class.java)
    override fun createBreakpointProperties(file: VirtualFile, line: Int) = HapantaBreakpointProperties()
}

// The IDEA DAP descriptor requires an exception type. Hapanta 1 exposes no exception filters.
internal class HiddenExceptions : XBreakpointType<
        XBreakpoint<HapantaBreakpointProperties>,
        HapantaBreakpointProperties,
        >(
    "hapanta-exception", "Hapanta exceptions",
) {
    override fun isAddBreakpointButtonVisible() = false
    override fun shouldShowInBreakpointsDialog(project: Project) = false
    override fun getDisplayText(breakpoint: XBreakpoint<HapantaBreakpointProperties>) = "Hapanta exception"
}
