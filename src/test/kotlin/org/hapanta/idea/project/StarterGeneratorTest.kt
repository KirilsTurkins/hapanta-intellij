package org.hapanta.idea.project

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class StarterGeneratorTest {
    @TempDir
    lateinit var temp: Path

    @Test
    fun keepsProjectNameAndIdeMetadata() {
        val root = Files.createDirectory(temp.resolve("Schöne Werkstatt"))
        Files.createDirectory(root.resolve(".idea"))
        StarterGenerator.generate(root, Starter.DESKTOP) { cwd, args ->
            assertEquals(listOf("new", "desktop"), args.take(2))
            val output = Path.of(args.last())
            assertEquals(cwd.resolve(root.fileName), output)
            assertFalse(Files.exists(output))
            Files.createDirectories(output.resolve("views"))
            Files.writeString(output.resolve("workspace.hap"), "⟨⟩")
        }
        assertEquals(setOf(".idea", "views", "workspace.hap"), children(root))
    }

    @Test
    fun preflightRejectsTheEntireStarterWhenOneNameConflicts() {
        val existing = Files.writeString(temp.resolve("main.hap"), "answer ← 42")
        assertThrows(IllegalArgumentException::class.java) {
            StarterGenerator.generate(temp, Starter.CLI) { _, args ->
                val output = Files.createDirectory(Path.of(args.last()))
                Files.writeString(output.resolve("workspace.hap"), "⟨⟩")
                Files.writeString(output.resolve("main.hap"), "unrelated")
            }
        }
        assertEquals("answer ← 42", Files.readString(existing))
        assertEquals(setOf("main.hap"), children(temp))
    }

    @Test
    fun cancelledGenerationCleansOnlyThePrivateStagingArea() {
        Files.createDirectory(temp.resolve(".git"))
        assertThrows(IllegalStateException::class.java) {
            StarterGenerator.generate(temp, Starter.BACKEND) { cwd, _ ->
                Files.createDirectories(cwd.resolve("nested/child"))
                error("cancelled")
            }
        }
        assertEquals(setOf(".git"), children(temp))
        StarterGenerator.generate(temp, Starter.EMPTY) { _, _ -> fail<Unit>("Empty projects must work offline") }
    }

    private fun children(root: Path) =
        Files.list(root).use { paths -> paths.map { it.fileName.toString() }.toList().toSet() }
}
