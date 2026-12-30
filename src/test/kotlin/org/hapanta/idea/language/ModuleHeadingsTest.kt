package org.hapanta.idea.language

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ModuleHeadingsTest {
    @Test
    fun onlyModuleLevelDefinitionsAreSearchable() {
        val text = """
            ⍝ Fake value ← 2
            𠀀table ← 2‿3
            answer ← "Name ⇐ 7"
            Plus ← +
            Transform x ⊨ ℤ
            ⟨proc: Inner⟩ Transform x∷ℤ[i:n] ⇐
                Local y ← y × 2
                Local x
            Transform 0 ⇐ 0
            ⎕ Main _ ⇐ 0
            ▦ Double n ← n × 2
            _ ← 0
            "quote ""and"" emoji 🚀" ⊨
                answer ≡ answer
        """.trimIndent()
        val headings = mutableListOf<Heading>()
        ModuleHeadings.scan(text, headings::add)
        assertEquals(
            listOf("𠀀table", "answer", "Plus", "Transform", "Transform", "Main", "Double", "quote \"and\" emoji 🚀"),
            headings.map { it.name },
        )
        assertEquals(listOf(2, 3, 4, 6, 9, 10, 11, 13), headings.map { it.line })
        assertEquals(HeadingKind.TEST, headings.last().kind)
        for (heading in headings.dropLast(1)) {
            assertEquals(heading.name, text.substring(heading.offset, heading.offset + heading.name.length))
        }
    }

    @Test
    fun incompleteGroupsNeverPublishNestedVerbsOrTestBodyText() {
        val headings = mutableListOf<Heading>()
        ModuleHeadings.scan("Valid ← 3\nx ← ⟨\n    n: 1,\n    f: {\n        wrong ← 2\n", headings::add)
        assertEquals(listOf("Valid", "x"), headings.map { it.name })
    }
}
