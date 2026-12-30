package org.hapanta.idea.execution

import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiManager
import org.hapanta.idea.manifest.manifest
import java.nio.file.Path

/** Called under read access. Share cached manifest PSI with completion, including unsaved edits. */
internal fun VirtualFile.contextTarget(project: Project, command: HapantaCommand): Path? {
    if (!isValid || !isInLocalFileSystem) return null
    if (command.requiresWorkspace && name == SourceTargets.WORKSPACE) return toNioPath()
    val start = if (isDirectory) this else parent
    val manager = PsiManager.getInstance(project)
    val directories = generateSequence(start) { it.parent }.map { directory ->
        ProgressManager.checkCanceled()
        val pkg = directory.findChild(SourceTargets.PACKAGE)
        SourceDirectory(
            directory.toNioPath(),
            workspace = directory.findChild(SourceTargets.WORKSPACE)?.isDirectory == false,
            manifest = pkg?.let(manager::findFile)?.manifest(),
            defaultTests = directory.findChild("tests.hap")?.isDirectory == false,
        )
    }
    return SourceTargets.forContext(command, toNioPath(), directories)
}
