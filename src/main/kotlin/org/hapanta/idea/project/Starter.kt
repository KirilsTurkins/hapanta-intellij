package org.hapanta.idea.project

import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path

internal enum class Starter(val id: String, private val title: String) {
    CLI("cli", "Terminal application"),
    DESKTOP("desktop", "Native desktop application"),
    BACKEND("backend", "HTTP service with identity and storage"),
    EMPTY("", "Empty project"),
    ;

    override fun toString() = title
}

/**
 * IDEA has already created the project directory and its .idea metadata.
 * The compiler requires a new destination and derives package names from the
 * last path component. Stage beside the metadata, preserving the exact name.
 */
internal object StarterGenerator {
    fun generate(root: Path, starter: Starter, run: (Path, List<String>) -> Unit) {
        if (starter == Starter.EMPTY) return
        val name = requireNotNull(root.fileName) { "Choose a project directory." }.toString()
        require(name.isNotBlank() && name != "." && name != ".." && name.none { it.isISOControl() || it == '"' }) {
            "The project name cannot contain quotes or control characters."
        }
        val stage = Files.createTempDirectory(root, ".hapanta-new-")
        try {
            val generated = stage.resolve(name)
            run(stage, listOf("new", starter.id, generated.toString()))
            val workspace = generated.resolve("workspace.hap")
            require(Files.isDirectory(generated, NOFOLLOW_LINKS) && Files.isRegularFile(workspace)) {
                "Hapanta did not create a workspace."
            }
            val entries = Files.list(generated).use { it.toList() }
            val conflict = entries.firstOrNull { Files.exists(root.resolve(it.fileName), NOFOLLOW_LINKS) }
            require(conflict == null) {
                "The project already contains ${conflict?.fileName}. Choose an empty directory."
            }
            // Never replace a file, even if it appeared after the preflight.
            entries.forEach { Files.move(it, root.resolve(it.fileName)) }
        } finally {
            Files.walk(stage).use { paths ->
                paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists)
            }
        }
    }
}
