package org.hapanta.idea.execution

import org.hapanta.idea.execution.HapantaCommand.*
import org.hapanta.idea.manifest.Manifest
import java.nio.file.Path

/** One directory on the way from a selected source to its workspace. */
internal data class SourceDirectory(
    val path: Path,
    val workspace: Boolean,
    val manifest: Manifest?,
    val defaultTests: Boolean,
) {
    val application get() = manifest?.root?.entry("entry") != null
    val hasTests get() = manifest != null && (defaultTests || manifest.root?.entry("tests") != null)
}

/** A nested library can use its parent's application or tests, up to the nearest workspace boundary. */
internal object SourceTargets {
    const val WORKSPACE = "workspace.hap"
    const val PACKAGE = "package.hap"

    fun forContext(command: HapantaCommand, file: Path, directories: Sequence<SourceDirectory>): Path? {
        if (command.requiresWorkspace) return directories.firstOrNull { it.workspace }?.path?.resolve(WORKSPACE)
        if (file.fileName?.toString() == WORKSPACE && command.supportsWorkspace) return file
        val tests = command == TEST || command == INTEGRATION
        if (!tests && command != RUN && command != BUILD) return explicit(command, file)

        for (dir in directories) {
            val matches = if (tests) dir.hasTests else dir.application
            if (matches) return dir.path
            if (dir.workspace) break
        }
        return explicit(command, file).takeUnless { it.fileName?.toString() == WORKSPACE }
    }

    fun explicit(command: HapantaCommand, source: Path): Path =
        if (!command.operatesOnManifest && source.fileName?.toString() == PACKAGE) source.parent else source
}
