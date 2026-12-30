package org.hapanta.idea.project

import org.hapanta.idea.toolchain.ReleaseFixture
import org.hapanta.idea.workspace.Workspace
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import java.nio.file.Files

@EnabledIfSystemProperty(named = "hapanta.test.release", matches = "true")
class StarterContractTest : ReleaseFixture() {
    @Test
    fun allInstalledStartersGenerateValidWorkspacesWithDistinctTargets() {
        val starters = Starter.entries.filter { it != Starter.EMPTY }
        val installed = query("new", "--list").lineSequence().filter(String::isNotBlank).map { it.substringBefore(' ') }
        assertEquals(starters.map { it.id }.toSet(), installed.toSet())
        for (starter in starters) {
            val directory = Files.createDirectory(root.resolve("sample ${starter.id}"))
            StarterGenerator.generate(directory, starter) { cwd, arguments ->
                query(
                    *arguments.toTypedArray(),
                    cwd = cwd
                )
            }
            val workspace = Workspace.parse(query("workspace", directory.toString(), "--json"))
            val main = workspace.members.single { it.entry == "main.Main" }
            assertEquals(directory, main.directory)
            assertEquals("tests", main.tests)
            assertTrue(main.needs.isNotEmpty())
            assertTrue(workspace.tasks.isNotEmpty())
            assertEquals(workspace.tasks.size, workspace.tasks.distinctBy { it.name }.size)
            if (starter == Starter.CLI) assertTrue(workspace.tasks.single { it.action == "run" }.requiresAllowRun)
            query("check", workspace.manifest.toString(), "--plan")
        }
    }
}
