package org.hapanta.idea.execution

import com.intellij.execution.filters.Filter
import com.intellij.execution.filters.HyperlinkInfo
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.vfs.LocalFileSystem
import java.nio.file.InvalidPathException
import java.nio.file.Path

internal class HapantaConsoleFilter(private val directory: Path) : Filter, DumbAware {
    override fun applyFilter(line: String, entireLength: Int): Filter.Result? {
        val match = location.find(line) ?: return null
        val path = try {
            directory.resolve(match.groupValues[1]).normalize()
        } catch (_: InvalidPathException) {
            return null
        }
        val row = match.groupValues[2].toIntOrNull()?.minus(1) ?: return null
        val column = match.groupValues[3].toIntOrNull()?.minus(1) ?: return null
        val link = HyperlinkInfo { project ->
            val file = LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path) ?: return@HyperlinkInfo
            val document = FileDocumentManager.getInstance().getDocument(file) ?: return@HyperlinkInfo
            if (row !in 0 until document.lineCount) return@HyperlinkInfo
            val start = document.getLineStartOffset(row)
            val text = document.charsSequence.subSequence(start, document.getLineEndOffset(row))
            val position = column.coerceIn(0, Character.codePointCount(text, 0, text.length))
            OpenFileDescriptor(project, file, row, Character.offsetByCodePoints(text, 0, position)).navigate(true)
        }
        val base = entireLength - line.length
        return Filter.Result(base + match.groups[1]!!.range.first, base + match.range.last + 1, link)
    }

    private companion object {
        val location = Regex("""^\s*(?:hapanta:\s+)?(.+?\.hap):(\d+):(\d+)(?=[:\s]|$)""", RegexOption.IGNORE_CASE)
    }
}
