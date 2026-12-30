package org.hapanta.idea.analysis

import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.vfs.VirtualFile
import org.hapanta.idea.language.isHapantaSource
import org.hapanta.idea.toolchain.HapantaToolchain
import org.hapanta.idea.toolchain.Installation
import java.nio.file.Path

/** Immutable document views captured under read access. Only dirty dependencies need overlays. */
internal class OpenSources private constructor(
    val path: Path,
    val stamp: Long,
    val saved: Boolean,
    val overlays: Map<Path, Long>,
    private val texts: Map<Path, CharSequence>,
    private val openVersions: Map<VirtualFile, Long>,
) {
    val text: CharSequence get() = texts.getValue(path)

    fun inspect(
        project: Project,
        kit: Installation,
        replacements: Map<Path, CharSequence> = emptyMap(),
        roots: List<Path> = listOf(path),
    ): String {
        val sources = if (replacements.isEmpty()) texts else texts + replacements
        return InspectionSnapshot.withFile(roots, sources) { snapshot ->
            val arguments = listOf("inspect", "--batch", snapshot.toString())
            val command = HapantaToolchain.command(project, path.parent, arguments, kit)
            HapantaToolchain.capture(command, timeoutMillis = if (roots.size > 1) 60_000 else 15_000).stdout
        }
    }

    fun isCurrent(project: Project, file: VirtualFile, document: Document): Boolean {
        if (!file.isValid || file.toNioPath() != path || stamp != document.modificationStamp) return false
        val current = capture(project, file, document)
        if (current.overlays != overlays) return false
        return openVersions.all { (source, version) ->
            source.isValid && (current.openVersions[source] ?: source.modificationStamp) == version
        }
    }

    companion object {
        fun capture(project: Project, source: VirtualFile, document: Document): OpenSources {
            val path = source.toNioPath()
            val manager = FileDocumentManager.getInstance()
            val stamps = linkedMapOf<Path, Long>()
            val texts = linkedMapOf(path to document.immutableCharSequence)
            val versions = mutableMapOf<VirtualFile, Long>()
            val files = FileEditorManager.getInstance(project).openFiles.toMutableSet()
            // Refactorings can change a document without opening an editor for it.
            for (unsaved in manager.unsavedDocuments) {
                val file = manager.getFile(unsaved) ?: continue
                if (file.isHapantaSource() && ProjectFileIndex.getInstance(project).isInContent(file)) files.add(file)
            }
            for (file in files) {
                if (file == source || !file.isHapantaSource()) continue
                val overlay = manager.getCachedDocument(file) ?: continue
                versions[file] = overlay.modificationStamp
                if (!manager.isDocumentUnsaved(overlay)) continue
                stamps[file.toNioPath()] = overlay.modificationStamp
                texts[file.toNioPath()] = overlay.immutableCharSequence
            }
            return OpenSources(
                path, document.modificationStamp, !manager.isDocumentUnsaved(document), stamps, texts, versions,
            )
        }
    }
}
