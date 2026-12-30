package org.hapanta.idea.smoke

import com.intellij.execution.executors.DefaultRunExecutor
import com.intellij.execution.testframework.sm.runner.ui.SMTRunnerConsoleView
import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.readAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.psi.search.GlobalSearchScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.hapanta.idea.execution.HapantaCommand
import java.nio.file.Files
import java.nio.file.Path

internal class ExecutionChecks(private val project: Project, private val directory: Path) {
    suspend fun testResults() {
        val path = Files.writeString(
            directory.resolve("assertions.hap"), """
            "first passes" ⊨
                4 = 2 + 2
            "second fails" ⊨
                3 = 2 + 2
        """.trimIndent() + "\n"
        )
        val source = checkNotNull(LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path))
        val run = IdeRunner(project).launch(path, DefaultRunExecutor.getRunExecutorInstance()) {
            command = HapantaCommand.TEST
        }
        val view = run.executionConsole as SMTRunnerConsoleView
        val process = checkNotNull(run.processHandler)
        withTimeout(30_000) {
            while (!process.isProcessTerminated) delay(100)
            while (withContext(Dispatchers.EDT) { view.resultsViewer.isRunning }) delay(100)
        }
        check(process.exitCode != 0)
        val results = withContext(Dispatchers.EDT) {
            val nodes = view.resultsViewer.testsRootNode.children
            val tests = nodes.associate { it.name to it.isDefect }
            check(tests == mapOf("first passes" to false, "second fails" to true)) { "IDE test results were $tests" }
            val locations = nodes.associate { it.name to it.locationUrl }
            check(locations["first passes"]?.endsWith("assertions.hap:1") == true) { locations }
            check(locations["second fails"]?.endsWith("assertions.hap:4") == true) { locations }
            nodes.toList()
        }
        readAction {
            val scope = GlobalSearchScope.allScope(project)
            for (node in results) {
                val location = checkNotNull(node.getLocation(project, scope)) {
                    "Broken test link: ${node.locationUrl}"
                }
                val element = location.psiElement
                val file = element.containingFile
                check(file.virtualFile == source)
                val line = checkNotNull(file.viewProvider.document).getLineNumber(element.textOffset) + 1
                check(line == if (node.isDefect) 4 else 1) { "${node.name} navigated to line $line" }
            }
        }
        println("IntelliJ test tree and source navigation passed for one passing and one failing assertion")
    }
}
