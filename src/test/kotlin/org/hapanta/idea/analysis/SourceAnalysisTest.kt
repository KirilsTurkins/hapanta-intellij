package org.hapanta.idea.analysis

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.nio.file.Path

class SourceAnalysisTest {
    @TempDir
    lateinit var root: Path

    @Test
    fun compilerAndLinterRangesMeetAtTheSameUtf16Span() {
        val text = SourceText("header\n🚀 ∑ 1")
        assertEquals(Span(10, 11), text.at(1, 2, 1, utf16 = false))
        assertEquals(Span(10, 11), text.at(1, 3, 1, utf16 = true))
        assertNull(text.at(2, 0, 0, utf16 = false))
        assertNull(text.at(1, 1, -1, utf16 = true))
        val reader = ReportReader(root.resolve("main.hap"), text)
        val warning = """{"file":"main.hap","line":2,"column":3,"width":1,"code":"H101","message":"unused"}"""
        val lint = reader.lint(warning + "\n" + warning.replace("main.hap", "unrelated.hap"))
        assertEquals(Span(10, 11), lint.single().span)
    }

    @Test
    fun diagnosticsHaveScalarWidthsAndIdentifyImportedSources() {
        val source = SourceText("x ← 𠀀abc + 2\n")
        val reader = ReportReader(root.resolve("main.hap"), source)
        val json = """{"schema":1,"diagnostics":[
            {"file":"main.hap","line":0,"column":4,"width":4,"stage":"checking","message":"unbound name"},
            {"file":"imports/other.hap","line":33,"column":45,"width":3,"stage":"syntax","message":"missing value"}
        ]}"""
        val errors = reader.inspection(json, batch = false).findings
        assertEquals(Span(4, 9), errors[0].span)
        assertEquals(Span(0, 1), errors[1].span)
        assertEquals("other.hap: missing value", errors[1].message)
        assertTrue(errors.all { it.error })
    }

    @Test
    fun reportsTrackDependencyPathsButOnlyShowLocalShapes() {
        val text = SourceText("xs ← 2‿3")
        val reader = ReportReader(root.resolve("main.hap"), text)
        val symbol = """{"file":"main.hap","name":"xs","role":"value","line":0,
            "utf16Column":0,"utf16Width":2,"type":"ℤ","shape":"[2]"}"""
        val json = """[{"schema":1,"tokens":[{},{}],"dependencies":["modules/../other.hap","missing.hap"],
            "symbols":[$symbol,${symbol.replace("main.hap", "other.hap")}]}]"""
        val report = reader.inspection(json, batch = true)
        assertEquals(setOf(root.resolve("other.hap"), root.resolve("missing.hap")), report.dependencies)
        assertEquals(listOf(FormHint(2, "ℤ[2]")), report.hints)
    }

    @Test
    fun batchUsesByteCountsAndLeavesNoSnapshotAfterFailure() {
        val name = Path.of("β.hap")
        val out = ByteArrayOutputStream()
        InspectionSnapshot.write(out, name, mapOf(name to "🚀"))
        assertEquals("1\n6\nβ.hap6\nβ.hap4\n🚀", out.toString(Charsets.UTF_8))
        var file: Path? = null
        assertThrows(IllegalStateException::class.java) {
            InspectionSnapshot.withFile(name, emptyMap()) {
                file = it
                error("interrupted")
            }
        }
        assertFalse(java.nio.file.Files.exists(file))
    }

    @Test
    fun ignoreIsOnlyOfferedForCompilerConfirmedParameters() {
        val source = SourceText("Double x ⇐ 2")
        val issue = Finding(Span(7, 8), 0, "H101", "Unused", false)
        val actions = SourceEdits.forFinding(source, issue, setOf(issue.span))
        assertEquals("_", actions.first().replacement)
        assertFalse(SourceEdits.forFinding(source, issue, emptySet()).any { it.replacement == "_" })
    }

    @Test
    fun suppressionKeepsExistingReasonAndIgnoresQuotedComments() {
        val line = "x ← \"⍝\" ⍝ lint:ignore H101 used by importers"
        val issue = Finding(Span(0, 1), 0, "H102", "Unused", false)
        val edit = SourceEdits.forFinding(SourceText(line), issue, emptySet()).single()
        assertEquals(
            "x ← \"⍝\" ⍝ lint:ignore H101,H102 used by importers",
            line.replaceRange(edit.span.start, edit.span.end, edit.replacement)
        )
    }

    @Test
    fun layoutFixesAreLocal() {
        fun fix(text: String, code: String, line: Int, span: Span): String {
            val issue = Finding(span, line, code, "Layout", false)
            val edit = SourceEdits.forFinding(SourceText(text), issue, emptySet()).single()
            return text.replaceRange(edit.span.start, edit.span.end, edit.replacement)
        }
        assertEquals("x\n", fix("x  \n", "H201", 0, Span(1, 3)))
        assertEquals("    x\n", fix("\tx\n", "H202", 0, Span(0, 1)))
        assertEquals("x\n", fix("x", "H203", 0, Span(1, 1)))
        assertEquals("x\n", fix("x\n\n", "H204", 1, Span(2, 2)))
    }
}
