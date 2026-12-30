package org.hapanta.idea.testing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AssertionOutputTest {
    @Test
    fun interleavedChunksAndUnterminatedFailure() {
        val results = mutableListOf<AssertionOutput.Result>()
        val parser = AssertionOutput(results::add)
        parser.append("PA", false)
        parser.append("FAIL  cart", true)
        parser.append("SS  first\r\nPASS  second 🚀\n", false)
        parser.append(" price\nC:/src/prices.hap:3:8: failed assertion", true)
        parser.finish(1)
        assertEquals(listOf("first", "second 🚀", "cart price"), results.map { it.title })
        assertEquals("C:/src/prices.hap:3:8: failed assertion", results.last().failure)
    }

    @Test
    fun compilationErrorsDoNotProduceAnEmptyGreenSuite() {
        val results = mutableListOf<AssertionOutput.Result>()
        val parser = AssertionOutput(results::add)
        parser.append("hapanta: missing source\n", true)
        parser.finish(1)
        assertEquals("hapanta: missing source", results.single().failure)
    }
}
