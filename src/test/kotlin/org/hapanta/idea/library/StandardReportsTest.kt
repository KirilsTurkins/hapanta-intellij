package org.hapanta.idea.library

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class StandardReportsTest {
    @TempDir
    lateinit var root: Path

    @Test
    fun rowsLinkModulesAndHelpersToThePackageThatOwnsTheirSource() {
        val reports = StandardReports(root)
        val pkg = reports.packages("hapanta/ui/views  std.ui.history,std.ui  wire=hapanta/formats/json").single()
        assertEquals(root.resolve("packages/ui/views/package.hap"), pkg.file)
        assertEquals("hapanta/formats/json", pkg.dependencies["wire"])
        val module = reports.modules("std.ui  hapanta/ui/views  ui.hap  74").single()
        assertEquals(pkg.name, module.owner)
        assertTrue(module.title in pkg.modules)
        assertEquals(pkg.file.resolveSibling("ui.hap"), module.file)
        val helper = reports.helpers(
            "hapanta/ui/views/appearance.Palette  2  packages/ui/views/appearance.hap:76  ui/views/ui,ui/views/state",
        ).single()
        assertEquals(76, helper.line)
        assertEquals(listOf("ui/views/ui", "ui/views/state"), helper.callers)
        assertTrue(helper.matches(listOf("palette", "ui/views/state")))
    }

    @Test
    fun rejectLocationsOutsideTheStandardLibrary() {
        val reports = StandardReports(root)
        assertThrows(IllegalArgumentException::class.java) {
            reports.modules("std.io  hapanta/../outside  read.hap  1")
        }
        assertThrows(IllegalArgumentException::class.java) {
            reports.helpers("hapanta/ui/draw.Paint  1  ../file.hap:2  ui/views/ui")
        }
    }
}
