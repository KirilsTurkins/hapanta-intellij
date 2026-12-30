package org.hapanta.idea.smoke

import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.writeAction
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.TextEditor
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.wm.ToolWindowId
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.util.ui.UIUtil
import com.intellij.xdebugger.XDebugSession
import com.intellij.xdebugger.XDebuggerManager
import com.intellij.xdebugger.breakpoints.XBreakpointType
import com.intellij.xdebugger.evaluation.XDebuggerEvaluator
import com.intellij.xdebugger.frame.XValue
import com.intellij.xdebugger.impl.ui.tree.nodes.XValueNodeImpl
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.hapanta.idea.debug.HapantaFunctionBreakpoint
import org.hapanta.idea.debug.HapantaLineBreakpoint
import java.nio.file.Files
import java.nio.file.Path
import javax.swing.JTree

/** Check both DAP responses and the Variables UI before resuming the process. */
internal class DebuggerChecks(private val project: Project, private val directory: Path) {
    private val debugger = XDebuggerManager.getInstance(project)

    suspend fun stepping() {
        val path = Files.writeString(
            directory.resolve("debug.hap"), """
            Double n∷ℤ ⇐
                twice ← n × 2
                twice
            ⎕ Main env ⇐
                base ← 21
                answer ← Double base
                shown ← ⎕ std.io.console.Print answer
                0
        """.trimIndent() + "\n"
        )
        debug(path, 5, "Double") {
            at(4)
            awaitVariables("env")
            withContext(Dispatchers.EDT) { resume() }
            at(5, previous = 4)
            evaluate("base", "21")
            withContext(Dispatchers.EDT) { resume() }
            at(1, previous = 5)
            evaluate("n", "21")
            withContext(Dispatchers.EDT) { stepOver(false) }
            at(2, previous = 1)
            evaluate("twice", "42")
            withContext(Dispatchers.EDT) { stepOut() }
            at(6, previous = 2)
            evaluate("answer", "42")
        }
        println("DAP entry, line and function breakpoints, evaluation, stepping and resume passed")
    }

    suspend fun example() {
        val path = directory.resolve("watch.hap")
        checkNotNull(javaClass.getResourceAsStream("readings.hap")).use { Files.copy(it, path) }
        val line = Files.readAllLines(path).indexOfFirst { "Print summary" in it }
        check(line >= 0)
        debug(path, line) {
            at(line, fileName = "watch.hap")
            evaluate("summary.total", "32")
        }
        println("Example breakpoint without stop on entry and summary.total watch passed")
    }

    private suspend fun debug(
        path: Path,
        line: Int,
        function: String? = null,
        verify: suspend XDebugSession.() -> Unit,
    ) {
        val file = checkNotNull(LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path))
        withContext(Dispatchers.EDT) {
            FileEditorManager.getInstance(project).openAndSelect<TextEditor>(file)
        }
        val types = XBreakpointType.EXTENSION_POINT_NAME
        val type = checkNotNull(types.findExtension(HapantaLineBreakpoint::class.java))
        val functionType = checkNotNull(types.findExtension(HapantaFunctionBreakpoint::class.java))
        val points = debugger.breakpointManager
        val breakpoints = withContext(Dispatchers.EDT) {
            writeAction {
                check(type.canPutAt(file, line, project))
                val properties = type.createBreakpointProperties(file, line)
                val location = points.addLineBreakpoint(type, file.url, line, properties)
                val named = function?.let {
                    points.addBreakpoint(functionType, functionType.createProperties().apply { name = it })
                }
                listOfNotNull(location, named)
            }
        }
        try {
            val run = IdeRunner(project).launch(path, DefaultDebugExecutor.getDebugExecutorInstance()) {
                stopOnEntry = function != null
            }
            val handler = checkNotNull(run.processHandler)
            val session = withTimeout(30_000) {
                while (debugger.debugSessions.none { it.debugProcess.processHandler == handler }) {
                    check(!handler.isProcessTerminated) { "Debugger exited before starting" }
                    delay(100)
                }
                debugger.debugSessions.single { it.debugProcess.processHandler == handler }
            }
            try {
                session.verify()
                withContext(Dispatchers.EDT) { session.resume() }
                withTimeout(20_000) {
                    while (!handler.isProcessTerminated) delay(100)
                }
            } finally {
                if (!handler.isProcessTerminated) withContext(Dispatchers.EDT) { session.stop() }
            }
        } finally {
            withContext(Dispatchers.EDT) { writeAction { breakpoints.forEach(points::removeBreakpoint) } }
        }
    }

    private suspend fun XDebugSession.at(
        line: Int,
        previous: Int? = null,
        fileName: String = "debug.hap",
    ) = withTimeout(30_000) {
        while (true) {
            val position = withContext(Dispatchers.EDT) { if (isSuspended) currentStackFrame?.sourcePosition else null }
            if (position != null && position.line != previous) {
                check(position.file.name == fileName && position.line == line) {
                    "Expected line ${line + 1}, stopped at ${position.file.name} line ${position.line + 1}"
                }
                println("Debugger suspended at line ${position.line + 1}")
                break
            }
            check(!debugProcess.processHandler.isProcessTerminated) { "Debugger exited before line ${line + 1}" }
            delay(100)
        }
    }

    private suspend fun XDebugSession.evaluate(expression: String, expected: String) {
        val completed = CompletableDeferred<XValue>()
        withContext(Dispatchers.EDT) {
            val evaluator = checkNotNull(currentStackFrame?.evaluator)
            evaluator.evaluate(expression, object : XDebuggerEvaluator.XEvaluationCallback {
                override fun evaluated(result: XValue) {
                    completed.complete(result)
                }

                override fun errorOccurred(errorMessage: String) {
                    completed.completeExceptionally(IllegalStateException(errorMessage))
                }
            }, currentPosition)
        }
        val value = withTimeout(10_000) { completed.await() }
        val actual = DebugValue.read(value)
        check(actual == expected) { "Expected $expression = $expected, found $actual" }
        if ('.' in expression) {
            awaitVariables(expression.substringBefore('.'))
        } else {
            awaitVariables(expression, expected)
        }
    }

    // The backend can answer evaluate before the debugger tab has requested its
    // children. Resume only once the Variables view has rendered this frame.
    private suspend fun awaitVariables(name: String, expected: String? = null) = withContext(Dispatchers.EDT) {
        var rows = emptyList<String>()
        val view = checkNotNull(ToolWindowManager.getInstance(project).getToolWindow(ToolWindowId.DEBUG))
        val ready = withTimeoutOrNull(10_000) {
            var found = false
            while (!found) {
                val trees = UIUtil.findComponentsOfType(view.component, JTree::class.java)
                val nodes = trees.flatMap { tree ->
                    (0 until tree.rowCount).mapNotNull { row ->
                        val node = tree.getPathForRow(row)?.lastPathComponent
                        if (node.toString().startsWith("Locals")) tree.expandRow(row)
                        node
                    }
                }
                rows = trees.map { it.javaClass.simpleName } + nodes.map { "${it.javaClass.simpleName} $it" }
                found = nodes.filterIsInstance<XValueNodeImpl>().any {
                    it.name == name && it.isComputed && (expected == null || it.rawValue == expected)
                }
                if (!found) delay(100)
            }
            true
        }
        check(ready == true) { "Expected $name in the Variables view, found $rows" }
    }
}
