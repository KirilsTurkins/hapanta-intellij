package org.hapanta.idea.execution

import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.psi.PsiManager
import com.intellij.util.concurrency.AppExecutorUtil
import org.hapanta.idea.manifest.ManifestNames
import org.hapanta.idea.manifest.ManifestSchema
import org.hapanta.idea.manifest.manifest
import java.nio.file.InvalidPathException
import java.nio.file.Path

/** Suggest names from the same manifest model as the editor, without running a compiler in Settings. */
internal class WorkspaceChoices(
    private val project: Project,
    private val lifetime: Disposable,
    fields: RunFields,
) {
    val task = fields.suggestions(HapantaRunOptions::task)
    val profile = fields.suggestions(HapantaRunOptions::profile)
    val member = fields.suggestions(HapantaRunOptions::member)
    private var requested: String? = null

    fun follow(source: String) {
        val path = source.trim().takeIf { it.endsWith(SourceTargets.WORKSPACE) }
        if (path == requested) return
        requested = path
        display(Names())
        if (path == null) return
        ReadAction.nonBlocking<Names> { names(path) }
            .expireWith(lifetime)
            .coalesceBy(this)
            .finishOnUiThread(ModalityState.defaultModalityState()) {
                if (requested == path) display(it)
            }
            .submit(AppExecutorUtil.getAppExecutorService())
    }

    private fun names(source: String): Names {
        val root = project.basePath ?: return Names()
        val path = try {
            Path.of(root).resolve(source).normalize()
        } catch (_: InvalidPathException) {
            return Names()
        }
        if (path.fileName?.toString() != SourceTargets.WORKSPACE) return Names()
        val file = LocalFileSystem.getInstance().findFileByNioFile(path) ?: return Names()
        val psi = PsiManager.getInstance(project).findFile(file) ?: return Names()
        val workspace = psi.manifest() ?: return Names()
        fun declared(key: String) = workspace.values(key, "name").filter { it.closed }.map { it.text }
        return Names(declared("tasks"), declared("profiles"), ManifestNames.candidates(psi, "tasks"))
    }

    private fun display(names: Names) {
        task.suggest(names.tasks)
        profile.suggest(ManifestSchema.bases + names.profiles)
        member.suggest(names.members)
    }

    private data class Names(
        val tasks: List<String> = emptyList(),
        val profiles: List<String> = emptyList(),
        val members: List<String> = emptyList(),
    )
}
