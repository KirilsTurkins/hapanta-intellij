package org.hapanta.idea.navigation

import org.hapanta.idea.analysis.InspectionSnapshot
import org.hapanta.idea.analysis.SourceText
import org.hapanta.idea.analysis.Span
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.nio.file.Path

class BindingSearchTest {
    @Test
    fun correctBindingAndUtf16ColumnWinOverIdenticalSpelling() {
        val name = "Scale"
        val text = "𠀀 ← Scale 1\n"
        val selection = Span(text.indexOf(name), text.indexOf(name) + name.length)
        val ref = """{"key":"a","line":0,"utf16Column":5,"utf16Width":5,"declaration":false}"""
        val symbol = """{"name":"Scale","role":"equation","binding":"a","shared":true}"""
        val report = """[{"schema":1,"references":[$ref],"symbols":[$symbol]}]"""
        val target = BindingSearch.select(report, SourceText(text), selection)
        assertTrue(target.shared)
        assertEquals(selection, target.origin.reads.single().spanIn(SourceText(text)))
        val results = target.matches(
            """[
                {"schema":1,"references":[${ref.replace("\"a\"", "\"b\"")}],"diagnostics":[{}]},
                {"schema":1,"references":[$ref,${ref.replace("false", "true")}]}
            ]""",
            2,
        )
        assertTrue(results[0].hasDiagnostics)
        assertTrue(results[0].reads.isEmpty())
        assertEquals(1, results[1].reads.size)
        assertThrows(IllegalArgumentException::class.java) { target.matches(report, 2) }
        assertThrows(IllegalArgumentException::class.java) {
            BindingSearch.select(
                report,
                SourceText(text),
                Span(0, 2)
            )
        }
    }

    @Test
    fun multipleRootsUseOrderedUtf8FieldsAndRejectInvalidCounts() {
        val roots = listOf(Path.of("a.hap"), Path.of("β.hap"))
        val out = ByteArrayOutputStream()
        InspectionSnapshot.write(out, roots, mapOf(roots[1] to "∑"))
        assertEquals("2\n5\na.hap6\nβ.hap6\nβ.hap3\n∑", out.toString(Charsets.UTF_8))
        for (invalid in listOf(emptyList(), List(513) { roots.first() })) {
            assertThrows(IllegalArgumentException::class.java) { InspectionSnapshot.write(out, invalid, emptyMap()) }
        }
    }
}
