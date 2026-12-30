package org.hapanta.idea.workspace

import org.hapanta.idea.toolchain.ReleaseFixture
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import java.nio.file.Files

@EnabledIfSystemProperty(named = "hapanta.test.release", matches = "true")
class DevelopmentContractTest : ReleaseFixture() {
    @Test
    fun backendReportsAReviewAndRejectsAnExternallyReplacedMarker() {
        val directory = root.resolve("local service")
        query("new", "backend", directory.toString())
        val report = Workspace.parse(query("workspace", directory.toString(), "--json"))
        val workspace = report.withDevelopment(Files.readString(report.manifest))
        val profile = workspace.members.mapNotNull { it.development }.single()
        assertTrue(DevelopmentOperation.PLAN in profile.operations)
        assertTrue(DevelopmentOperation.ENROLL in profile.operations)
        assertFalse(DevelopmentOperation.JOBS in profile.operations)
        assertFalse(DevelopmentOperation.MIGRATE in profile.operations)
        profile.checkCurrent()

        val plan = query(*DevelopmentOperation.PLAN.arguments(directory).toTypedArray(), cwd = directory)
        val review = checkNotNull(SchemaReview.parse(plan)) { plan }
        assertEquals(1L, review.version)
        assertTrue(review.steps.any { "users" in it })
        assertFalse(review.destructive)
        review.checkMarker(directory)
        Files.writeString(directory.resolve("state/control/review.json"), "\"something else\"")
        assertThrows(IllegalStateException::class.java) { review.checkMarker(directory) }
    }
}
