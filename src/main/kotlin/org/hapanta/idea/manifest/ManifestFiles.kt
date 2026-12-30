package org.hapanta.idea.manifest

import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiFile
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import org.hapanta.idea.language.HapantaFileType

internal fun PsiFile.manifest(): Manifest? {
    if (fileType !== HapantaFileType || !ManifestSchema.isManifest(name) || textLength > 1_048_576) return null
    return CachedValuesManager.getCachedValue(this) {
        CachedValueProvider.Result.create(Manifest.parse(name, viewProvider.contents), this)
    }
}

/** Resolve only local manifest paths. Do not follow links, absolute paths or parent traversal. */
internal object ManifestFiles {
    fun relative(section: String, key: String, value: String): String? {
        if (value.isBlank() || value.any { it == '\\' || it == ':' || it.isISOControl() }) return null
        if (value.split('/').any { it in setOf("", ".", "..", ".hapanta") }) return null
        return when {
            section == "workspace.hap" && key == "members" -> "$value/package.hap"
            section == "development" && key == "member" -> "$value/package.hap"
            section == "resources" -> value
            section != "package.hap" || '/' in value -> null
            key == "entry" && value.endsWith(".Main") -> value.removeSuffix(".Main") + ".hap"
            key == "tests" || key == "exposes" -> "$value.hap"
            else -> null
        }
    }

    fun find(directory: VirtualFile, relative: String): VirtualFile? {
        var current = directory
        for (part in relative.split('/')) {
            current = current.findChild(part) ?: return null
            if (current.`is`(com.intellij.openapi.vfs.VFileProperty.SYMLINK)) return null
        }
        return current.takeUnless { it.isDirectory }
    }

    fun candidates(directory: VirtualFile, section: String, key: String): List<String> = when {
        section == "package.hap" && key in setOf("entry", "tests", "exposes") -> directory.children.asSequence()
            .filter { !it.isDirectory && it.extension == "hap" && !ManifestSchema.isManifest(it.name) }
            .map { if (key == "entry") "${it.nameWithoutExtension}.Main" else it.nameWithoutExtension }
            .toList()

        section == "workspace.hap" && key == "members" -> directory.children.asSequence()
            .filter { it.isDirectory && it.name != ".hapanta" }
            .filter { it.findChild("package.hap") != null && it.findChild("workspace.hap") == null }
            .map { it.name }.toList()

        else -> emptyList()
    }
}
