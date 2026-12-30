package org.hapanta.idea.execution

import java.nio.file.Files
import java.nio.file.Path

/** Distribution options are deliberately separate from local run grants. */
internal data class ArchiveOptions(
    val version: String = "",
    val applicationId: String = "",
    val projectRoles: Boolean = false,
    val required: List<String> = emptyList(),
    val optional: List<String> = emptyList(),
    val notices: List<String> = emptyList(),
    val resources: List<String> = emptyList(),
    val sourceMap: Path? = null,
) {
    fun validate(command: HapantaCommand, source: Path, output: Path?) {
        if (command == HapantaCommand.LIBRARY) {
            require(Files.isRegularFile(source.resolve(SourceTargets.PACKAGE))) {
                "Choose a package with exposed modules."
            }
            require(version.isNotBlank()) { "Specify an exact version for the source library." }
            require(output == null || output.toString().endsWith(".hlib")) { "A library output must end in .hlib." }
        } else {
            require(output != null && output.toString().endsWith(".hir")) { "Choose a .hir output file." }
            require(!projectRoles || Files.isDirectory(source)) {
                "Importing development roles requires a package directory."
            }
            require((required + optional).distinct().size == required.size + optional.size) {
                "List each role only once."
            }
            require(sourceMap == null || sourceMap.toString().endsWith(".json")) { "A source map must end in .json." }
        }
    }

    fun parameters(command: HapantaCommand, source: Path, output: Path?): List<String> = buildList {
        val library = command == HapantaCommand.LIBRARY
        add(if (library) "build" else "pack")
        add(source.toString())
        if (library) addAll(listOf("--library", version))
        if (output != null) addAll(listOf("-o", output.toString()))
        if (library) return@buildList
        if (applicationId.isNotBlank()) addAll(listOf("--id", applicationId))
        if (version.isNotBlank()) addAll(listOf("--app-version", version))
        if (projectRoles) add("--project-roles")
        required.forEach { addAll(listOf("--require", it)) }
        optional.forEach { addAll(listOf("--optional", it)) }
        notices.forEach { addAll(listOf("--notice", it)) }
        resources.forEach { addAll(listOf("--resource", it)) }
        if (sourceMap != null) addAll(listOf("--source-map", sourceMap.toString()))
    }
}
