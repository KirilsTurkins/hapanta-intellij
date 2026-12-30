package org.hapanta.idea.archive

import org.hapanta.idea.execution.ArchiveOptions
import org.hapanta.idea.execution.HapantaCommand
import org.hapanta.idea.execution.Launch
import org.hapanta.idea.toolchain.ReleaseFixture
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import java.nio.file.Files

@EnabledIfSystemProperty(named = "hapanta.test.release", matches = "true")
class ArchiveContractTest : ReleaseFixture() {
    @Test
    fun applicationAndLibraryRoundTripThroughTheOfficialInspectionTools() {
        val main = Files.writeString(root.resolve("main.hap"), "⎕ Main env ⇐ 0\n")
        val license = Files.writeString(root.resolve("App License.txt"), "A development fixture\n")
        val app = root.resolve("command.hir")
        val options = ArchiveOptions(
            applicationId = "example.tool", version = "1.2", required = listOf("argv"),
            optional = listOf("stdout"), notices = listOf(license.toString()),
            resources = listOf("note=App License.txt"), sourceMap = root.resolve("command.json"),
        )
        val pack = Launch(HapantaCommand.PACK, main, root, output = app, archive = options)
        pack.validate()
        query(*pack.parameters().toTypedArray())
        assertTrue(Files.isRegularFile(options.sourceMap))
        val report = ArchiveReport.parse(query("inspect-release", app.toString(), "--json"), ArchiveKind.APPLICATION)
        assertEquals("example.tool", report.overview.title)
        assertEquals("argv", report.overview.fields["Required roles"])
        assertEquals("stdout", report.overview.fields["Optional roles"])
        assertEquals("note", report.search("resource").single().title)

        val sources = Files.createDirectory(root.resolve("Library source"))
        Files.writeString(sources.resolve("package.hap"), """⟨name: "example/math", exposes: ["math"]⟩""" + "\n")
        Files.writeString(sources.resolve("math.hap"), "Double n ⇐ n × 2\n")
        val library = root.resolve("math.hlib")
        val build = pack.copy(command = HapantaCommand.LIBRARY, target = sources, output = library)
        build.validate()
        query(*build.parameters().toTypedArray())
        val inventory = ArchiveReport.parse(query("inspect-library", library.toString(), "--json"), ArchiveKind.LIBRARY)
        assertEquals("1.2", inventory.overview.fields["Version"])
        assertEquals("math", inventory.search("example/math public").single().title)
        assertEquals(64, inventory.overview.digest?.length)
    }
}
