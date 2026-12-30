package org.hapanta.idea.glyphs

import com.intellij.model.Pointer
import com.intellij.openapi.util.text.StringUtil.escapeXmlEntities
import com.intellij.platform.backend.documentation.DocumentationResult
import com.intellij.platform.backend.documentation.DocumentationTarget
import com.intellij.platform.backend.documentation.DocumentationTargetProvider
import com.intellij.platform.backend.presentation.TargetPresentation
import com.intellij.psi.PsiFile
import org.hapanta.idea.language.HapantaFileType
import org.hapanta.idea.language.HapantaToken

internal class GlyphDocumentation : DocumentationTargetProvider {
    override fun documentationTargets(file: PsiFile, offset: Int): List<DocumentationTarget> {
        if (file.fileType !== HapantaFileType) return emptyList()
        val entry = file.glyphAt(offset) ?: return emptyList()
        return listOf(Target(entry))
    }

    private class Target(private val glyph: Glyph) : DocumentationTarget {
        private val title = "${glyph.spelling}  ${glyph.name}"

        override fun createPointer(): Pointer<Target> = Pointer.hardPointer(this)
        override fun computePresentation(): TargetPresentation = TargetPresentation.builder(title).presentation()

        override fun computeDocumentation(): DocumentationResult {
            val footer = listOf(glyph.category, glyph.unicode, glyph.shortcuts)
                .filter(String::isNotBlank).joinToString("  ·  ")
            return DocumentationResult.documentation(
                "<div class='definition'><pre>${escapeXmlEntities(title)}</pre></div>" +
                        "<div class='content'><p>${escapeXmlEntities(glyph.description)}</p>" +
                        "<p><code>${escapeXmlEntities(glyph.example)}</code></p>" +
                        "<p>${escapeXmlEntities(footer)}</p></div>",
            )
        }
    }
}

internal fun PsiFile.glyphAt(offset: Int): Glyph? {
    if (offset !in 0 until textLength) return null
    val leaf = findElementAt(offset) ?: return null
    val token = leaf.node.elementType as? HapantaToken ?: return null
    return GlyphCatalog.atToken(token.kind, leaf.text, offset - leaf.textRange.startOffset)
}
