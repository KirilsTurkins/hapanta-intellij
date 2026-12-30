package org.hapanta.idea.workspace

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class DevelopmentProfileTest {
    @TempDir
    lateinit var root: Path

    @Test
    fun memberGrantsStayWithTheNamedApplication() {
        val source = """
            ⟨members: ["client" ⋄ "api"], development: [
                ⟨member: "client", grants: ["window"]⟩ ⋄
                ⟨member: "api", grants: ["identity" ⋄ "queue"], rights: ["users.read"]⟩
            ]⟩
        """.trimIndent()
        val path = Files.writeString(root.resolve("workspace.hap"), source)
        val profiles = DevelopmentProfile.parse(path, source)
        assertFalse(root in profiles)
        assertTrue(profiles.getValue(root.resolve("client")).operations.isEmpty())
        val api = profiles.getValue(root.resolve("api"))
        assertEquals(listOf("users.read"), api.rights)
        assertEquals(DevelopmentOperation.entries - DevelopmentOperation.MIGRATE, api.operations)
        api.checkCurrent()
        Files.writeString(path, source.replace("users.read", "users.write"))
        assertThrows(IllegalStateException::class.java, api::checkCurrent)
    }

    @Test
    fun regularApplicationsDoNotExposeManagementAndEnrollmentIsLocal() {
        val source = """⟨development: ⟨grants: ["argv" ⋄ "stdout"]⟩⟩"""
        val profile = DevelopmentProfile.parse(root.resolve("workspace.hap"), source).getValue(root)
        assertTrue(profile.operations.isEmpty())
        val directory = root.resolve("my app")
        val arguments = DevelopmentOperation.ENROLL.arguments(directory)
        assertEquals(listOf("account", "add", directory.toString()), arguments)
        assertEquals(
            listOf("account", "remove", directory.toString()),
            DevelopmentOperation.REVOKE.arguments(directory)
        )
    }

    @Test
    fun nonstandardPlanOutputCannotOfferAnApplyButton() {
        val report = """{"previous":0,"version":1,"steps":["add"],"destructive":true,
            "lock":"exclusive","rollback":"manual","checksum":"${"a".repeat(64)}"}"""
        assertTrue(checkNotNull(SchemaReview.parse(report)).destructive)
        assertNull(SchemaReview.parse(report.replace("true", "\"false\"")))
        assertNull(SchemaReview.parse(report.replace("add\"", "add\", null")))
        assertNull(SchemaReview.parse(report.replace("aaa", "xxx")))
        assertNull(SchemaReview.parse("custom change output"))
    }
}
