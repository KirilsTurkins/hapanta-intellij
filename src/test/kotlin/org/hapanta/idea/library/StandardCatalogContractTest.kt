package org.hapanta.idea.library

import org.hapanta.idea.language.Heading
import org.hapanta.idea.language.ModuleHeadings
import org.hapanta.idea.toolchain.InstallationLocator
import org.hapanta.idea.toolchain.ReleaseFixture
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import java.nio.file.Files
import java.nio.file.Path

@EnabledIfSystemProperty(named = "hapanta.test.release", matches = "true")
class StandardCatalogContractTest : ReleaseFixture() {
    @Test
    fun librarySearchResolvesEveryRowAndReadsTheCorrectSourceComment() {
        val standard = InstallationLocator().find().compiler.parent.resolve("standard")
        val catalog = query("standard")
        val rows = StandardSymbol.parse(standard, catalog)
        assertEquals(catalog.lineSequence().count { it.startsWith("std.") }, rows.size)
        for ((file, symbols) in rows.groupBy { it.file }) {
            val headings = mutableListOf<Heading>()
            ModuleHeadings.scan(Files.readString(file), headings::add)
            for (symbol in symbols) {
                assertTrue(headings.any { it.name == symbol.member && it.line == symbol.line }) {
                    "Missing ${symbol.qualifiedName} at $file:${symbol.line}"
                }
            }
        }
        val run = rows.single { it.qualifiedName == "std.ui.Run" }
        assertTrue(run.matches(listOf("ui", "window", "dyad")))
        assertEquals(run.file, Path.of(query("source", "std.ui.Run", "--path").trim()))
        val documented = run.withDocumentation(Files.readAllLines(run.file))
        assertEquals("⎕ window Run spec", documented.signature)
        assertTrue("native window" in documented.documentation)
    }

    @Test
    fun packagesAndModulesAgreeWithThePublicSymbols() {
        val standard = InstallationLocator().find().compiler.parent.resolve("standard")
        val reports = StandardReports(standard)
        val members = StandardSymbol.parse(standard, query("standard")).groupBy { it.module }
        val packages = reports.packages(query("standard", "--packages")).associateBy { it.name }
        val modules = reports.modules(query("standard", "--modules"))
        assertEquals(members.keys, modules.map { it.title }.toSet())
        for (module in modules) {
            val pkg = packages.getValue(module.owner)
            assertTrue(Files.isRegularFile(pkg.file)) { pkg.file.toString() }
            assertTrue(module.title in pkg.modules)
            val symbols = members.getValue(module.title)
            assertEquals(symbols.size, module.members)
            assertTrue(symbols.all { it.file == module.file })
        }
    }
}
