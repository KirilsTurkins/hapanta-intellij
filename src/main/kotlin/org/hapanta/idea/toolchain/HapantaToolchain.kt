package org.hapanta.idea.toolchain

import com.intellij.execution.ExecutionException
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.execution.process.ProcessOutput
import com.intellij.ide.trustedProjects.TrustedProjects
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import org.hapanta.idea.settings.HapantaSettings
import java.nio.file.Path

/** The single boundary for launching local tools, shared by the IDE, LSP and debugger. */
internal object HapantaToolchain {
    private val locator = InstallationLocator()

    fun isTrusted(project: Project) = TrustedProjects.isProjectTrusted(project)

    fun resolve(project: Project, override: String = HapantaSettings.get(project).compiler): Installation {
        if (!isTrusted(project)) throw ExecutionException("Trust this project before running Hapanta tools.")
        return try {
            locator.find(override)
        } catch (error: InstallationException) {
            throw ExecutionException(error.message, error)
        }
    }

    fun command(
        project: Project,
        directory: Path,
        arguments: List<String>,
        installation: Installation = resolve(project),
    ): GeneralCommandLine {
        if (!isTrusted(project)) throw ExecutionException("Trust this project before running Hapanta tools.")
        val tool = CompanionTool.entries.find { it.command == arguments.firstOrNull() }
        if (tool != null && !installation.has(tool)) {
            val name = installation.executable(tool).fileName
            throw ExecutionException("${tool.title} is missing. Install $name beside ${installation.compiler}.")
        }
        return GeneralCommandLine(installation.compiler.toString())
            .withCharset(Charsets.UTF_8)
            .withWorkingDirectory(directory)
            .withParameters(arguments)
    }

    /** For non-interactive queries only. Run and Debug own their long-lived process handlers. */
    fun capture(
        command: GeneralCommandLine,
        timeoutMillis: Int = 15_000,
        accepted: Set<Int> = setOf(0),
    ): ProcessOutput {
        ProgressManager.checkCanceled()
        val handler = CapturingProcessHandler(command)
        val indicator = ProgressManager.getInstance().progressIndicator
        val output = if (indicator != null) {
            handler.runProcessWithProgressIndicator(indicator, timeoutMillis, true)
        } else {
            handler.runProcess(timeoutMillis)
        }
        if (output.isCancelled) throw ProcessCanceledException()
        if (output.isTimeout) throw ExecutionException("Hapanta timed out after ${timeoutMillis / 1000} seconds.")
        if (output.exitCode !in accepted) {
            val detail = output.stderr.ifBlank { output.stdout }.trim().take(1000)
            throw ExecutionException(detail.ifBlank { "Hapanta exited with code ${output.exitCode}." })
        }
        return output
    }
}
