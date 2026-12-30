package org.hapanta.idea.archive

import com.intellij.openapi.fileTypes.FileType
import com.intellij.openapi.fileTypes.FileTypeRegistry
import com.intellij.openapi.util.io.ByteSequence
import com.intellij.openapi.vfs.VirtualFile
import org.hapanta.idea.language.HapantaIcons

internal object ArchiveFileType : FileType {
    override fun getName() = "Hapanta archive"
    override fun getDescription() = "Hapanta source library or portable release"
    override fun getDefaultExtension() = "hlib"
    override fun getIcon() = HapantaIcons.manifest
    override fun isBinary() = true
}

/** Other compilers use .hir for text. Claim only Hapanta's binary signatures. */
internal class ArchiveDetector : FileTypeRegistry.FileTypeDetector {
    override fun getDesiredContentPrefixLength() = 8

    override fun detect(file: VirtualFile, firstBytes: ByteSequence, firstCharsIfText: CharSequence?): FileType? {
        val magic = when (ArchiveKind.forExtension(file.extension)) {
            ArchiveKind.LIBRARY -> "HAPLIB\u001a"
            ArchiveKind.APPLICATION -> "HAPANTA\u001a"
            null -> return null
        }
        if (firstBytes.length() < magic.length) return null
        return ArchiveFileType.takeIf { magic.indices.all { firstBytes.byteAt(it).toInt() == magic[it].code } }
    }
}
