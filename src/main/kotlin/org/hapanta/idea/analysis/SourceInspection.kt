package org.hapanta.idea.analysis

import com.google.gson.JsonParseException
import com.intellij.execution.ExecutionException
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import org.hapanta.idea.settings.HapantaSettings
import org.hapanta.idea.toolchain.CompanionTool
import org.hapanta.idea.toolchain.HapantaToolchain
import org.hapanta.idea.toolchain.LintWarning
import java.io.IOException
import java.nio.file.Path
import java.util.concurrent.CancellationException

internal data class AnalysisKey(
    val path: Path,
    val stamp: Long,
    val saved: Boolean,
    val settings: HapantaSettings,
    val hints: Boolean,
    val serverRunning: Boolean,
    val overlays: Map<Path, Long>,
)

internal data class AnalysisRequest(
    val project: Project,
    val key: AnalysisKey,
    val sources: OpenSources,
    val cached: AnalysisResult?,
)

internal data class AnalysisResult(val key: AnalysisKey, val analysis: SourceAnalysis, val reusable: Boolean = true)

/** Coordinate the compiler and optional linter in the background. Either tool can fail independently. */
internal object SourceInspection {
    private val log = Logger.getInstance(SourceInspection::class.java)

    fun analyze(request: AnalysisRequest): AnalysisResult {
        request.cached?.let { return it }
        val key = request.key
        val kit = query { HapantaToolchain.resolve(request.project, key.settings.compiler) }
            ?: return AnalysisResult(key, SourceAnalysis(), reusable = false)
        val text = request.sources.text.toString()
        val reader = ReportReader(key.path, SourceText(text))
        val lint = key.saved && key.settings.lint && kit.has(CompanionTool.LINT)
        val lintReport = if (lint) query {
            val args = LintWarning.arguments(key.path, key.settings.disabledWarnings, json = true)
            val command = HapantaToolchain.command(request.project, key.path.parent, args, kit)
            reader.lint(HapantaToolchain.capture(command, accepted = setOf(0, 1)).stdout)
        } else emptyList()

        val findings = lintReport.orEmpty()
        val inspect = key.hints || !key.serverRunning || findings.any { it.code == "H101" }
        val analysis = if (inspect) query {
            reader.inspection(request.sources.inspect(request.project, kit), batch = true)
        } else null

        // Suppress the linter's duplicate parse error only when another provider owns that diagnostic.
        val diagnostics = if (key.serverRunning) emptyList() else analysis?.findings.orEmpty()
        val warnings = findings.filterNot { it.code == "H001" && (key.serverRunning || diagnostics.isNotEmpty()) }
        val report = (analysis ?: SourceAnalysis()).copy(
            hints = if (key.hints) analysis?.hints.orEmpty() else emptyList(),
            findings = diagnostics + warnings,
        )
        return AnalysisResult(key, report, reusable = lintReport != null && (!inspect || analysis != null))
    }

    private inline fun <T> query(action: () -> T): T? {
        ProgressManager.checkCanceled()
        return try {
            action()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: ExecutionException) {
            log.debug("Hapanta query unavailable", error)
            null
        } catch (error: IOException) {
            log.debug("Could not read the Hapanta report", error)
            null
        } catch (error: JsonParseException) {
            log.warn("Invalid Hapanta JSON report", error)
            null
        } catch (error: IllegalStateException) {
            log.warn("Unexpected Hapanta report format", error)
            null
        } catch (error: IllegalArgumentException) {
            log.debug("Unsupported Hapanta snapshot", error)
            null
        }
    }
}
