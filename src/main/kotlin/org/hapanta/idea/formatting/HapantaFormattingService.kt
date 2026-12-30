package org.hapanta.idea.formatting

import com.intellij.execution.ExecutionException
import com.intellij.formatting.service.AsyncDocumentFormattingService
import com.intellij.formatting.service.AsyncFormattingRequest
import com.intellij.formatting.service.FormattingService
import com.intellij.openapi.progress.ProcessCanceledException
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiFile
import org.hapanta.idea.language.isHapantaSource
import org.hapanta.idea.toolchain.HapantaToolchain
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean

internal class HapantaFormattingService : AsyncDocumentFormattingService() {
    override fun getName() = "Hapanta"
    override fun getNotificationGroupId() = "Hapanta"
    override fun getFeatures() = emptySet<FormattingService.Feature>()

    override fun canFormat(file: PsiFile) =
        file.virtualFile.isHapantaSource() && HapantaToolchain.isTrusted(file.project)

    override fun createFormattingTask(request: AsyncFormattingRequest): FormattingTask? {
        // Hapanta fmt only formats a complete file. Never expand a selection into a whole-file edit.
        if (request.isQuickFormat || request.formattingRanges.any {
                it.startOffset != 0 || it.endOffset != request.documentText.length
            }
        ) return null
        return FormatTask(request)
    }

    private class FormatTask(private val request: AsyncFormattingRequest) : FormattingTask {
        private val cancelled = AtomicBoolean()

        override fun cancel(): Boolean = cancelled.compareAndSet(false, true)

        override fun run() {
            if (cancelled.get()) return
            try {
                val formatted = format(request.context.project, request.documentText)
                if (!cancelled.get()) request.onTextReady(formatted)
            } catch (error: ProcessCanceledException) {
                throw error
            } catch (error: ExecutionException) {
                if (!cancelled.get()) request.onError("Hapanta formatter", error.message.orEmpty())
            } catch (error: IOException) {
                if (!cancelled.get()) request.onError("Hapanta formatter", error.message.orEmpty())
            }
        }
    }

    companion object {
        /** fmt has no stdin mode. Only the private copy is writable by the tool. */
        fun format(project: Project, source: String): String {
            val file = Files.createTempFile("hapanta-format-", ".hap")
            try {
                Files.writeString(file, source)
                val command = HapantaToolchain.command(project, file.parent, listOf("fmt", "-w", file.toString()))
                HapantaToolchain.capture(command)
                return Files.readString(file)
            } finally {
                Files.deleteIfExists(file)
            }
        }
    }
}
