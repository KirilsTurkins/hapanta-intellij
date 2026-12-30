package org.hapanta.idea.testing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class AssertionLocationsTest {
    @TempDir
    lateinit var root: Path

    @Test
    fun packageTestsNavigateToTheNamedModuleAndAmbiguousTitlesHaveNoLink() {
        Files.writeString(root.resolve("package.hap"), """⟨tests: "checks"⟩""")
        Files.writeString(
            root.resolve("checks.hap"), """
            ⍝ "ignored" ⊨
            "sum 🚀" ⊨
                3 = 1 + 2
            "repeat" ⊨ 1 = 1
            "repeat" ⊨ 2 = 2
        """.trimIndent()
        )
        val locations = AssertionLocations(root, root)
        val base = "file://${root.toString().replace('\\', '/')}"
        assertEquals("$base/checks.hap:2", locations.location(AssertionOutput.Result("sum 🚀")))
        assertNull(locations.location(AssertionOutput.Result("repeat")))
        assertNull(locations.location(AssertionOutput.Result("ignored")))
        val failure = AssertionOutput.Result("repeat", "sub directory/example.hap:15:12: failed assertion")
        assertEquals("$base/sub directory/example.hap:15", locations.location(failure))
    }
}
