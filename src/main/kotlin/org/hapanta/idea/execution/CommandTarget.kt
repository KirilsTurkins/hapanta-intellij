package org.hapanta.idea.execution

import org.hapanta.idea.execution.HapantaCommand.*
import java.io.File

/**
 * One set of rules for the configuration editor and the command line.
 * Changing the command must never forward a field hidden by the new selection.
 */
internal class CommandTarget(
    val cmd: HapantaCommand,
    path: String,
    selectTests: Boolean = false,
    debug: Boolean = false,
) {
    private val name = path.trim().substringAfterLast('/').substringAfterLast('\\')
    val workspace = cmd.requiresWorkspace || cmd.supportsWorkspace && name == SourceTargets.WORKSPACE
    val release = cmd == BUNDLE || cmd.acceptsRelease && name.endsWith(".hir")
    val output = !workspace && cmd.acceptsOutput
    val canSelectTests = !workspace && !release && (cmd == BUILD || cmd == EXPLAIN)
    val tests = canSelectTests && selectTests
    val development = !workspace && !release && !tests && cmd.acceptsDevelopmentOptions
    val grants = !workspace && !tests && (cmd.acceptsGrants || release && cmd == CHECK)
    val canDebug = cmd == RUN && !release
    val canBuildDebug = cmd == BUILD && !workspace && !release && !tests
    val debugBuild = canBuildDebug && debug
    val deployment = cmd == BUNDLE || cmd == BUILD && !workspace && !tests && !debugBuild
    val gpu = !workspace && cmd.acceptsGpuMode
    val optimize = cmd.supportsOptimization && !(release && cmd == CHECK)
    val instructions = !workspace && optimize && cmd != CHECK
}

internal object BuildHost {
    val windows = File.separatorChar == '\\'
    private val arm = System.getProperty("os.arch") in setOf("aarch64", "arm64")
    val commands = HapantaCommand.entries.filter { windows || it != BUNDLE }.toTypedArray()
    val instructions =
        InstructionSet.entries.filter { !arm || it == InstructionSet.HOST || it == InstructionSet.SCALAR }
            .toTypedArray()
}
