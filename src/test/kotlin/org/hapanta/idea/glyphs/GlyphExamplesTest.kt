package org.hapanta.idea.glyphs

import org.hapanta.idea.toolchain.ReleaseFixture
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import java.nio.file.Files

@EnabledIfSystemProperty(named = "hapanta.test.release", matches = "true")
class GlyphExamplesTest : ReleaseFixture() {
    @Test
    fun executableValueExamplesInThePickerMatchTheRelease() {
        // Explanations of headings, forms and context-dependent fragments have prose on the right.
        val value = Regex("""^(?:[0-9¯⟨"\[(]|true|false)""")
        val cases = buildList {
            for ((index, glyph) in GlyphCatalog.entries.withIndex()) {
                for (example in glyph.example.split(" · ")) {
                    val pair = example.split(" gives ")
                    if (pair.size != 2 || !value.containsMatchIn(pair.last())) continue
                    val expression = pair.first().substringBefore('⍝').trim()
                    add("\"Example ${size + 1} for glyph ${index + 1}\" ⊨\n    ($expression) ≡ (${pair.last()})\n")
                }
            }
        }
        assertTrue(cases.size >= 116)
        val file = Files.writeString(root.resolve("examples.hap"), cases.joinToString("\n"))
        val result = query("test", file.toString())
        assertEquals(cases.size, result.lineSequence().count { it.startsWith("PASS  ") })
    }
}
