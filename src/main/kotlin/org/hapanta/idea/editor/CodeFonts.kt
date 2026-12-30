package org.hapanta.idea.editor

import com.intellij.openapi.editor.colors.EditorColorsManager
import java.awt.Font

/** Use the user's editor font when possible, falling back only inside the plugin's own views. */
internal object CodeFonts {
    fun forText(text: String, size: Int): Font {
        val family = EditorColorsManager.getInstance().globalScheme.editorFontName
        val primary = Font(family, Font.PLAIN, size)
        if (primary.canDisplayUpTo(text) == -1) return primary
        // A logical font can draw from several installed families on the same line.
        return listOf(Font.MONOSPACED, Font.DIALOG, "DejaVu Sans Mono", "Segoe UI Symbol")
            .asSequence().map { Font(it, Font.PLAIN, size) }
            .firstOrNull { it.canDisplayUpTo(text) == -1 } ?: primary
    }
}
