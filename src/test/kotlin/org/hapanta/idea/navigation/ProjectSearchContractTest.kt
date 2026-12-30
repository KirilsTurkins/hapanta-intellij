package org.hapanta.idea.navigation

import org.hapanta.idea.analysis.InspectionSnapshot
import org.hapanta.idea.analysis.SourceText
import org.hapanta.idea.analysis.Span
import org.hapanta.idea.toolchain.ReleaseFixture
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import java.nio.file.Files
import java.nio.file.Path

@EnabledIfSystemProperty(named = "hapanta.test.release", matches = "true")
class ProjectSearchContractTest : ReleaseFixture() {
    @Test
    fun overloadsAcrossModulesFollowTheUnsavedDeclaration() {
        val module = Files.writeString(root.resolve("meter.hap"), "Old x ⇐ x\n")
        val definitions = "Scale ratio∷ℚ ⇐ ratio ÷ 3\nScale x∷ℤ ⇐ 2 × x\nresult ← Scale 2\n"
        val caller = Files.writeString(root.resolve("caller.hap"), "𠀀 ← here.meter.Scale 3\n")
        val unrelated = Files.writeString(root.resolve("other.hap"), "Scale a ⇐ 1 + a\nx ← Scale 5\n")
        fun inspect(vararg files: Path) = InspectionSnapshot.withFile(files.asList(), mapOf(module to definitions)) {
            query("inspect", "--batch", it.toString())
        }

        val origin = inspect(module)
        for (column in listOf(0, definitions.indexOf("Scale x"))) {
            val target = BindingSearch.select(origin, SourceText(definitions), Span(column, column + 5))
            assertTrue(target.shared)
            assertFalse(target.origin.hasDiagnostics)
            assertEquals(2, target.origin.reads.single().line)
            val (other, reads) = target.matches(inspect(unrelated, caller), 2)
            assertFalse(reads.hasDiagnostics)
            assertTrue(other.reads.isEmpty())
            assertEquals(Files.readString(caller).indexOf("Scale"), reads.reads.single().column)
        }
    }

    @Test
    fun privateParametersOnlySearchTheCurrentFile() {
        val declaration = "Scale x ⇐ x × 2\nEcho x ⇐ x\n"
        val file = Files.writeString(root.resolve("meter.hap"), declaration)
        val report = InspectionSnapshot.withFile(file, emptyMap()) { query("inspect", "--batch", it.toString()) }
        val target = BindingSearch.select(report, SourceText(declaration), Span(6, 7))
        assertFalse(target.shared)
        assertEquals(listOf(Occurrence(0, 10, 1)), target.origin.reads)
    }
}
