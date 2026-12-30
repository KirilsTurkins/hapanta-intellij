package org.hapanta.idea.refactoring

import org.hapanta.idea.analysis.InspectionSnapshot
import org.hapanta.idea.analysis.ReportReader
import org.hapanta.idea.analysis.SourceBindings
import org.hapanta.idea.analysis.SourceText
import org.hapanta.idea.toolchain.ReleaseFixture
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import java.nio.file.Files

@EnabledIfSystemProperty(named = "hapanta.test.release", matches = "true")
class RenameContractTest : ReleaseFixture() {
    private fun edit(text: String, offset: Int, name: String, bindings: SourceBindings = inspect(text)): BindingEdit {
        val symbol = bindings.declarations.single { it.span.start == offset }
        return BindingEdit.prepare(text, bindings, symbol.key, symbol.name, name, definesBinding = true)
    }

    private fun inspect(text: String) = root.resolve("rename.hap").let { source ->
        if (Files.notExists(source)) Files.writeString(source, "")
        val json =
            InspectionSnapshot.withFile(source, mapOf(source to text)) { query("inspect", "--batch", it.toString()) }
        ReportReader(source, SourceText(text)).bindings(json)
    }

    @Test
    fun onlyTheChosenParameterChangesDespiteRepeatedSpellings() {
        val text = "⍝ n\nDouble n ← n × 2\nTwice n ← Double n\nlabel ← \"n\"\n"
        val rename = edit(text, text.indexOf("n ←"), "number")
        assertEquals("⍝ n\nDouble number ← number × 2\nTwice n ← Double n\nlabel ← \"n\"\n", rename.preview)
        rename.verify(inspect(rename.preview))
    }

    @Test
    fun changedDeclarationColumnsAreComparedByBinding() {
        val text = "Double n ← n × 2\nanswer ← Double 21\n"
        val rename = edit(text, 0, "ScaleByTwo")
        assertEquals("ScaleByTwo n ← n × 2\nanswer ← ScaleByTwo 21\n", rename.preview)
        rename.verify(inspect(rename.preview))
    }

    @Test
    fun rejectsCaptureEvenWhenTheNewSourceCompiles() {
        val text = "base ← 3\nAdd n ← base + n\nanswer ← Add 4\n"
        val rename = edit(text, 0, "n")
        val after = inspect(rename.preview)
        assertThrows(IllegalArgumentException::class.java) { rename.verify(after) }
    }

    @Test
    fun entryPointAndInvalidNamesAreRejected() {
        val text = "Double n ⇐ n × 2\n⎕ Main _ ⇐ 0\n"
        val before = inspect(text)
        assertThrows(IllegalArgumentException::class.java) { edit(text, text.indexOf("Main"), "Start", before) }
        for (invalid in listOf("Word", "i32", "true", "_", "n m", "", "2", "v⍝", "n")) {
            assertThrows(IllegalArgumentException::class.java) { edit(text, 7, invalid, before) }
        }
    }

    @Test
    fun overloadsAndTheirCallersUseOneProjectSnapshot() {
        val module = Files.writeString(root.resolve("meter.hap"), "Old x ⇐ x\n")
        val caller = Files.writeString(root.resolve("caller.hap"), "⍝ Scale\n")
        val files = listOf(module, caller)
        val source = listOf(
            "Scale ratio∷ℚ ⇐ ratio ÷ 3\nScale x∷ℤ ⇐ 2 × x\nresult ← Scale 2\n",
            "Scale y ← 3 × y\n𠀀 ← here.meter.Scale 21\nlocal ← Scale 2\n",
        )
        fun report(texts: List<String>): List<SourceBindings> {
            val readers = files.zip(texts) { file, text -> ReportReader(file, SourceText(text)) }
            val json = InspectionSnapshot.withFile(files, files.zip(texts).toMap()) {
                query("inspect", "--batch", it.toString())
            }
            return ReportReader.readBindings(json, readers)
        }

        val before = report(source)
        val key = before.first().declarations.first().key
        val edits = source.mapIndexed { index, text ->
            BindingEdit.prepare(text, before[index], key, "Scale", "Amplify", definesBinding = index == 0)
        }
        assertEquals(2, edits[0].definitions)
        assertEquals(source[0].replace("Scale", "Amplify"), edits[0].preview)
        assertEquals(source[1].replace(".Scale", ".Amplify"), edits[1].preview)
        val after = report(edits.map { it.preview })
        edits.zip(after).forEach { (edit, bindings) -> edit.verify(bindings) }
        assertEquals("Old x ⇐ x\n", Files.readString(module))
        assertEquals("⍝ Scale\n", Files.readString(caller))
    }
}
