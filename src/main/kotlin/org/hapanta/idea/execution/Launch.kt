package org.hapanta.idea.execution

import org.hapanta.idea.execution.HapantaCommand.*
import org.hapanta.idea.toolchain.LintWarning
import java.nio.file.Files
import java.nio.file.Path

/** A resolved launch, shared by the process runner and debug adapter. Every item is one argv token. */
internal data class Launch(
    val command: HapantaCommand,
    val target: Path,
    val directory: Path,
    val arguments: List<String> = emptyList(),
    val grants: List<String> = emptyList(),
    val input: Path? = null,
    val output: Path? = null,
    val stopOnEntry: Boolean = true,
    val timings: Boolean = false,
    val noOptimize: Boolean = false,
    val beforeIr: Boolean = false,
    val options: WorkspaceOptions = WorkspaceOptions(),
    val disabledWarnings: Set<LintWarning> = emptySet(),
    val archive: ArchiveOptions = ArchiveOptions(),
    val native: NativeOptions = NativeOptions(),
) {
    private val manifest = target.fileName?.toString() == SourceTargets.WORKSPACE
    val scope = CommandTarget(command, target.toString(), native.tests, native.debugBuild)
    val workspace get() = scope.workspace

    fun validate() {
        require(Files.isDirectory(directory)) { "Working directory does not exist." }
        if (scope.release) {
            require(Files.isRegularFile(target) && target.toString().endsWith(".hir")) {
                "Select an application .hir file."
            }
        } else {
            val isSource = Files.isRegularFile(target) && target.toString().endsWith(".hap", true)
            require(Files.isDirectory(target) || isSource) {
                "Select a saved .hap file, a package directory or workspace.hap."
            }
        }
        require(!manifest || workspace || command.operatesOnManifest) {
            "${command.label} cannot target workspace.hap."
        }
        require(!command.requiresWorkspace || manifest) { "Select a workspace.hap file for ${command.label}." }
        if (scope.output) require(output != target) { "Choose an output path different from the input." }
        when {
            workspace -> options.validate(command)
            command.producesArchive -> archive.validate(command, target, output)
            else -> native.validate(scope, target, grants, output)
        }
        if (command == RUN && input != null) {
            require(Files.isRegularFile(input)) { "Standard input file does not exist." }
        }
    }

    fun parameters(): List<String> {
        val path = target.toString()
        return when (command) {
            FETCH -> listOfNotNull(
                "fetch", target.parent.toString(), "--locked", "--offline".takeIf { options.offline },
            )

            STANDARD_USED -> listOf("standard", "--used", path)
            BINDINGS -> listOf("standard", "--bindings", "--used", path)
            LINT -> LintWarning.arguments(target, disabledWarnings, json = false)
            FORMAT_CHECK -> listOf("fmt", path)
            PACK, LIBRARY -> archive.parameters(command, target, output)
            else -> {
                val verb = when (command) {
                    TASK -> "build"
                    CLEAN_PLAN -> "clean"
                    INTEGRATION -> "test"
                    else -> command.id
                }
                val flags = if (workspace) options.flags(command, noOptimize) else programFlags()
                listOf(verb, path) + flags
            }
        }
    }

    private fun programFlags() = buildList {
        if (command == INTEGRATION) addAll(listOf("--profile", "integration"))
        if (scope.grants) for (grant in grants) addAll(listOf("--grant", grant))
        if (scope.output && output != null) addAll(listOf("-o", output.toString()))
        if (command == EXPLAIN) {
            if (beforeIr) add("--ir-before")
            add("--ir")
        }
        if (timings && (command == TEST || command == INTEGRATION)) add("--timings")
        if (noOptimize && scope.optimize) add("--no-opt")
        addAll(native.flags(scope))
        if (command.acceptsArguments && arguments.isNotEmpty()) {
            add("--")
            addAll(arguments)
        }
    }

    fun debugArguments(): Map<String, Any> {
        require(scope.canDebug) { "Debugging requires a Run configuration targeting source or a package." }
        require(!noOptimize && native.canDebug) {
            "The Hapanta 1 debugger cannot apply denied roles, peer paths, extra resources or compiler overrides. " +
                    "Use Run for this configuration or create a separate Debug configuration."
        }
        return buildMap {
            put("program", target.toString())
            put("cwd", directory.toString())
            put("args", arguments)
            put("grants", grants)
            put("stopOnEntry", stopOnEntry)
            if (input != null) put("stdin", input.toString())
        }
    }
}
