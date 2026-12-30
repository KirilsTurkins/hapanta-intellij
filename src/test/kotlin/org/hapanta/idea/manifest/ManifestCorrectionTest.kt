package org.hapanta.idea.manifest

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ManifestCorrectionTest {
    private fun correction(source: String, near: String, file: String = "workspace.hap") =
        ManifestCorrection.find(Manifest.parse(file, source), source.indexOf(near))

    @Test
    fun correctOnlyTheKeyEvenWhenTheCompilerUnderlinesTheValue() {
        for (misspelling in listOf("enrty", "enry", "entrys", "entrz", "ENTRY")) {
            val text = """⟨name: "local/tool", $misspelling: "main.Main"⟩"""
            val edit = checkNotNull(correction(text, "main.Main", "package.hap"))
            assertEquals("entry", edit.replacement)
            assertEquals(text.indexOf(misspelling), edit.offset)
        }
    }

    @Test
    fun choicesAreScopedAndUserDefinedSpellingIsPreserved() {
        val subject = """⟨tasks: [⟨name: "night", action: "biuld"⟩]⟩"""
        assertEquals("build", correction(subject, "biuld")?.replacement)
        assertNull(correction(subject.replace("biuld", "build"), "build"))
        assertNull(correction("""⟨tasks: [⟨name: "biuld"⟩]⟩""", "biuld"))
        assertNull(correction("""⟨development: ⟨grants: ["filse"]⟩⟩""", "filse"))
        assertNull(correction("""⟨name: "local/a", needs: ⟨entyr: "a"⟩⟩""", "entyr", "package.hap"))
        assertNull(correction("""⟨entry: "app.Main", enrty: ""⟩""", "enrty", "package.hap"))
    }
}
