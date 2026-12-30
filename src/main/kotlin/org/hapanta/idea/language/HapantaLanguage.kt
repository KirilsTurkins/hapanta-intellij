package org.hapanta.idea.language

import com.intellij.ide.IconProvider
import com.intellij.lang.Commenter
import com.intellij.lang.Language
import com.intellij.openapi.fileTypes.LanguageFileType
import com.intellij.openapi.util.IconLoader
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import javax.swing.Icon

object HapantaLanguage : Language("Hapanta")

object HapantaFileType : LanguageFileType(HapantaLanguage) {
    override fun getName() = "Hapanta"
    override fun getDescription() = "Hapanta source file"
    override fun getDefaultExtension() = "hap"
    override fun getIcon() = HapantaIcons.file
}

internal object HapantaIcons {
    val file = load("hapanta")
    val workspace = load("workspace")
    val manifest = load("package")

    private fun load(name: String) = IconLoader.getIcon("/icons/$name.svg", HapantaIcons::class.java)
}

internal class ManifestIcons : IconProvider() {
    override fun getIcon(element: PsiElement, flags: Int): Icon? {
        if (element !is PsiFile || element.fileType !== HapantaFileType) return null
        return when (element.name) {
            "package.hap" -> HapantaIcons.manifest
            "workspace.hap", "workspace.lock" -> HapantaIcons.workspace
            else -> null
        }
    }
}

internal fun VirtualFile?.isHapantaSource() = this != null && isInLocalFileSystem &&
        !isDirectory && extension.equals("hap", ignoreCase = true) && fileType === HapantaFileType

internal fun VirtualFile?.isProgramSource() = isHapantaSource() &&
        this?.name != "workspace.hap" && this?.name != "package.hap"

internal class HapantaCommenter : Commenter {
    override fun getLineCommentPrefix() = "⍝"
    override fun getBlockCommentPrefix(): String? = null
    override fun getBlockCommentSuffix(): String? = null
    override fun getCommentedBlockCommentPrefix(): String? = null
    override fun getCommentedBlockCommentSuffix(): String? = null
}
