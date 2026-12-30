package org.hapanta.idea.navigation

import com.intellij.util.indexing.DataIndexer
import com.intellij.util.indexing.DefaultFileTypeSpecificInputFilter
import com.intellij.util.indexing.FileContent
import com.intellij.util.indexing.ID
import com.intellij.util.indexing.ScalarIndexExtension
import com.intellij.util.io.EnumeratorStringDescriptor
import org.hapanta.idea.language.HapantaFileType
import org.hapanta.idea.language.HapantaScanner
import org.hapanta.idea.language.TokenKind

/** Hapanta includes names such as ∆Rate and supplementary CJK characters in its own word boundaries. */
internal class IdentifierIndex : ScalarIndexExtension<String>() {
    override fun getName() = ID_KEY
    override fun getVersion() = 1
    override fun dependsOnFileContent() = true
    override fun getInputFilter() = DefaultFileTypeSpecificInputFilter(HapantaFileType)
    override fun getKeyDescriptor() = EnumeratorStringDescriptor.INSTANCE

    override fun getIndexer() = DataIndexer<String, Void?, FileContent> { file ->
        val text = file.contentAsText
        val scanner = HapantaScanner(text)
        buildMap {
            while (true) {
                when (scanner.next()) {
                    null -> break
                    TokenKind.NAME, TokenKind.VERB -> put(text.subSequence(scanner.start, scanner.end).toString(), null)
                    else -> continue
                }
            }
        }
    }

    companion object {
        val ID_KEY = ID.create<String, Void>("org.hapanta.idea.navigation.IdentifierIndex")
    }
}
