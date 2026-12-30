package org.hapanta.idea.manifest

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ManifestTest {
    @Test
    fun completionUsesOnlyTheInnermostRecordAndHandlesPartialInput() {
        val text = """
            ⟨tasks: [
                ⟨name: "check-them", action: "check"⟩ ⋄
                ⟨name: "publish", action: "pack", ve
        """.trimIndent()
        val at = Manifest.parse("workspace.hap", text).recordAt(text.length)!!
        assertEquals("tasks", at.section)
        assertEquals("pack", at.value("action"))
        assertEquals(
            setOf("version", "id", "description", "profile", "packages", "depends"),
            at.remaining(text.length).map { it.name }.toSet()
        )
    }

    @Test
    fun separatesCommentsStringsAndNestedFieldsFromPackageKeys() {
        val text = """
            ⟨name: "our/app", ⍝ tests: "fake"
                needs: ⟨entry: "x/y"⟩, ⍝ ,
                entry: "main.Main", resources: ⟨logo: "a,b⟩.svg"⟩⟩
        """.trimIndent()
        val metadata = Manifest.parse("package.hap", text)
        assertEquals("main.Main", metadata.root?.value("entry"))
        assertNull(metadata.recordAt(text.indexOf("fake")))
        assertNull(metadata.root?.entry("tests"))
        assertEquals("a,b⟩.svg", metadata.values("resources", "logo").single().text)
        val beforeName = text.indexOf("name")
        assertTrue(metadata.root!!.remaining(beforeName).any { it.name == "name" })
        assertEquals(listOf("exposes", "tests"), metadata.root!!.remaining(text.lastIndex).map { it.name })
    }

    @Test
    fun dynamicReferencesUseThisWorkspaceAndExcludeSelfDependencies() {
        val text = """
            ⟨profiles: [⟨name: "portable", cpu: "scalar"⟩],
             tasks: [⟨name: "ship", depends: [""], profile: ""⟩ ⋄ ⟨name: "prepare", action: "build"⟩]⟩
        """.trimIndent()
        val metadata = Manifest.parse("workspace.hap", text)
        val task = metadata.recordAt(text.indexOf("ship"))!!
        assertEquals(
            listOf("check", "test", "build", "verify", "prepare"),
            metadata.choices(task, task.entry("depends")!!)
        )
        assertEquals(ManifestSchema.bases + "portable", metadata.choices(task, task.entry("profile")!!))
    }

    @Test
    fun manifestLinksRespectModuleAndPackageBoundaries() {
        assertEquals("main.hap", ManifestFiles.relative("package.hap", "entry", "main.Main"))
        assertEquals("ui/views/package.hap", ManifestFiles.relative("workspace.hap", "members", "ui/views"))
        assertEquals("images/icon.svg", ManifestFiles.relative("resources", "logo", "images/icon.svg"))
        for (invalid in listOf("..", "../outside", "lib/.hapanta", "/abs", "C:/abs", "a\\b", "nested//file")) {
            assertNull(ManifestFiles.relative("resources", "icon", invalid))
            assertNull(ManifestFiles.relative("workspace.hap", "members", invalid))
        }
        assertNull(ManifestFiles.relative("package.hap", "tests", "a/b"))
    }
}
