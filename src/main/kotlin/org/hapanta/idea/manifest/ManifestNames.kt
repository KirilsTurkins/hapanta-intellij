package org.hapanta.idea.manifest

import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager

/** Use the current PSI, including unsaved edits. Resolve only explicitly listed workspace members. */
internal object ManifestNames {
    fun namesPackages(section: String, key: String) = section == "needs" || section == "tasks" && key == "packages"

    fun candidates(file: PsiFile, section: String): List<String> = definitions(file, section)
        .filterNot { it.file === file }.map { it.value.text }

    fun declaration(file: PsiFile, section: String, name: String): PsiElement? {
        val definition = definitions(file, section).singleOrNull { it.value.text == name } ?: return null
        return definition.file.findElementAt(definition.value.start)
    }

    private data class Definition(val file: PsiFile, val value: Literal)

    private fun definitions(file: PsiFile, section: String): List<Definition> {
        val parent = file.virtualFile?.parent ?: return emptyList()
        val manager = PsiManager.getInstance(file.project)
        val manifest = generateSequence(parent) { it.parent }
            .mapNotNull { ManifestFiles.find(it, "workspace.hap") }.firstOrNull() ?: return emptyList()
        val root = manifest.parent ?: return emptyList()
        val workspaceFile = manager.findFile(manifest) ?: return emptyList()
        val workspace = workspaceFile.manifest() ?: return emptyList()

        return buildList {
            fun member(path: VirtualFile?) {
                ProgressManager.checkCanceled()
                val pkg = path?.let(manager::findFile) ?: return
                val name = pkg.manifest()?.root?.entry("name")?.values?.singleOrNull() ?: return
                if (name.closed && name.text.isNotBlank()) add(Definition(pkg, name))
            }
            member(ManifestFiles.find(root, "package.hap"))
            for (entry in workspace.values("workspace.hap", "members")) {
                val path = ManifestFiles.relative("workspace.hap", "members", entry.text) ?: continue
                member(ManifestFiles.find(root, path))
            }
            if (section == "needs") {
                for (name in workspace.values("libraries", "name")) add(Definition(workspaceFile, name))
            }
        }
    }
}
