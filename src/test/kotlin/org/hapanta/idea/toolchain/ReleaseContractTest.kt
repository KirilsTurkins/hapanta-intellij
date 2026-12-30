package org.hapanta.idea.toolchain

import com.google.gson.JsonParser
import org.hapanta.idea.analysis.InspectionSnapshot
import org.hapanta.idea.analysis.ReportReader
import org.hapanta.idea.analysis.SourceText
import org.hapanta.idea.glyphs.GlyphCatalog
import org.hapanta.idea.language.HapantaScanner
import org.hapanta.idea.language.LanguageFacts
import org.hapanta.idea.language.TokenKind
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import java.nio.file.Files
import java.nio.file.Path

@EnabledIfSystemProperty(named = "hapanta.test.release", matches = "true")
class ReleaseContractTest : ReleaseFixture() {
    @Test
    fun languageTablesAndEveryPublishedExampleMatchTheInstalledCompiler() {
        val language = JsonParser.parseString(query("inspect", "--language")).asJsonObject
        fun strings(name: String) = language.getAsJsonArray(name).map { it.asString }
        assertEquals("1", language["version"].asString)
        assertEquals(LanguageFacts.forms.toList(), strings("forms"))
        assertEquals(LanguageFacts.semanticTypes, strings("tokenTypes"))
        assertEquals(LanguageFacts.semanticModifiers, strings("tokenModifiers"))
        val glyphs = language.getAsJsonArray("glyphs").map { it.asJsonObject }
        assertEquals(GlyphCatalog.entries.map { it.spelling }, glyphs.map { it["spelling"].asString })
        for ((entry, released) in GlyphCatalog.entries.zip(glyphs)) {
            assertEquals(released["reading"].asString, entry.name)
            assertEquals(released["unicode"].asString, entry.unicode)
            assertScannable(released["example"].asString, entry.name)
        }
    }

    @Test
    fun allInstalledStandardLibrarySourcesAreScannable() {
        val packages = InstallationLocator().find().compiler.parent.resolve("standard/packages")
        val files = Files.walk(packages).use { paths ->
            paths.filter { it.toString().endsWith(".hap") && Files.isRegularFile(it) }.toList()
        }
        assertTrue(files.isNotEmpty())
        files.forEach { assertScannable(Files.readString(it), packages.relativize(it).toString()) }
    }

    private fun assertScannable(text: String, origin: String) {
        val scanner = HapantaScanner(text)
        while (true) {
            val kind = scanner.next() ?: break
            if (kind == TokenKind.INVALID || scanner.end <= scanner.start) {
                val token = text.substring(scanner.start, scanner.end)
                fail<Unit>("$origin at offset ${scanner.start} has $kind token '$token'")
            }
        }
        assertEquals(text.length, scanner.end, origin)
    }

    @Test
    fun theGettingStartedProgramHasTheDocumentedOutputAndTwoPassingTests() {
        val file = Files.copy(Path.of("examples/readings.hap"), root.resolve("readings.hap")).toString()
        assertEquals("⟨samples: 3, total: 32⟩", query("run", file).trim())
        val tests = query("test", file).lineSequence().filter { it.startsWith("PASS  ") }
        assertEquals(2, tests.count())
        query("lint", file)
        query("fmt", file)
    }

    @Test
    fun lintWarningChoicesUseOnlyReleasedCodesAndDoNotMaskErrors() {
        val known = query("lint", "--list-rules").lineSequence().filter { it.startsWith("H1") || it.startsWith("H2") }
        assertEquals(LintWarning.entries.map { "${it.name}  ${it.title}" }, known.toList())
        val file = Files.writeString(root.resolve("sample.hap"), "Double unused ⇐ 2 × 100\n")
        val disable = setOf(LintWarning.H101, LintWarning.H104)
        val options = LintWarning.arguments(file, disable, json = true)
        assertTrue(query(*options.toTypedArray()).isBlank())
        Files.writeString(file, "bad ←\n")
        assertTrue("H001" in query(*options.toTypedArray(), status = 1))
    }

    @Test
    fun overlayUsesUnsavedUnicodeSourceAndLintReadsTheSavedVersion() {
        val file = Files.writeString(root.resolve("sample.hap"), "Double unused ⇐ 2 × 100\n")
        val snapshot = "xs ← 2‿3‿4\n"
        val output = InspectionSnapshot.withFile(file, mapOf(file to snapshot)) {
            query("inspect", "--batch", it.toString())
        }
        val view = ReportReader(file, SourceText(snapshot)).inspection(output, batch = true)
        assertTrue(view.findings.isEmpty())
        assertEquals("ℤ[3]", view.hints.single().form)
        val warnings = ReportReader(file, SourceText(Files.readString(file)))
            .lint(query("lint", "--jsonl", file.toString(), status = 1))
        assertEquals(setOf("H101", "H104"), warnings.map { it.code }.toSet())
    }
}
