package org.hapanta.idea.execution

import org.hapanta.idea.execution.HapantaCommand.*
import java.nio.file.Files
import java.nio.file.Path

internal enum class InstructionSet(private val label: String, val flag: String? = null) {
    HOST("Host defaults"),
    SCALAR("Scalar", "--scalar"),
    SSE2("SSE2", "--sse2"),
    MAX_256("Up to 256-bit", "--max256"),
    ;

    override fun toString() = label
}

internal enum class GpuMode(private val label: String, val flag: String? = null) {
    AUTOMATIC("Automatic"),
    TRACE("Trace device selection", "--gpu-trace"),
    PROBE("Probe eligible hardware", "--gpu-probe"),
    ;

    override fun toString() = label
}

internal enum class Deployment(private val label: String, val id: String? = null) {
    DEFAULT("Compiler default"),
    DESKTOP("Desktop", "desktop"),
    MANAGED("Managed service", "managed"),
    ;

    override fun toString() = label
}

internal data class NativeOptions(
    val denied: List<String> = emptyList(),
    val peer: Path? = null,
    val resources: List<String> = emptyList(),
    val instructions: InstructionSet = InstructionSet.HOST,
    val debugBuild: Boolean = false,
    val debugMap: Path? = null,
    val tests: Boolean = false,
    val gpu: GpuMode = GpuMode.AUTOMATIC,
    val deployment: Deployment = Deployment.DEFAULT,
    val allowUnsigned: Boolean = false,
    val kernelIr: Boolean = false,
) {
    val canDebug
        get() = denied.isEmpty() && peer == null && resources.isEmpty() &&
                instructions == InstructionSet.HOST && gpu == GpuMode.AUTOMATIC

    fun validate(scope: CommandTarget, target: Path, grants: List<String>, output: Path?) {
        if (scope.instructions) require(instructions in BuildHost.instructions) {
            "The selected instruction set is unavailable on this machine."
        }
        if (scope.deployment && deployment != Deployment.DEFAULT || scope.cmd == BUNDLE) {
            require(BuildHost.windows) { "Hapanta 1 launcher deployment requires Windows." }
        }
        if (scope.cmd == BUNDLE) {
            require(output != null && output.toString().endsWith(".exe")) { "Choose an .exe output file." }
            require(allowUnsigned) { "Confirm this is a local unsigned build. Use the Hapanta CLI for signed bundles." }
        }
        if (scope.cmd == KERNELS) {
            require(Files.isRegularFile(target)) { "Choose a .hap source file to compile kernels." }
            require(output != null && output != target) { "Choose an output path for the object file." }
        }
        if (scope.debugBuild && debugMap != null) {
            require(debugMap != target && debugMap != output) { "Choose a separate file for the debug map." }
        }
        if (!scope.development) return
        if (denied.isNotEmpty() || peer != null) {
            require(Files.isDirectory(target)) { "Denying a role or specifying a peer requires a package directory." }
        }
        require(peer == null || Files.isRegularFile(peer.resolve(SourceTargets.PACKAGE))) {
            "Select a peer package directory."
        }
        require(grants.none { it.substringBefore('=') in denied }) { "A role cannot be both granted and denied." }
    }

    fun flags(scope: CommandTarget): List<String> = buildList {
        if (scope.development) {
            denied.forEach { addAll(listOf("--deny", it)) }
            if (peer != null) addAll(listOf("--peer", peer.toString()))
            resources.forEach { addAll(listOf("--resource", it)) }
        }
        if (scope.tests) add("--tests")
        if (scope.instructions) instructions.flag?.let(::add)
        if (scope.gpu) gpu.flag?.let(::add)
        if (scope.debugBuild) {
            add("--debug")
            if (debugMap != null) addAll(listOf("--debug-map", debugMap.toString()))
        }
        if (scope.deployment) deployment.id?.let { addAll(listOf("--deployment", it)) }
        if (scope.release && allowUnsigned) add("--allow-unsigned")
        if (scope.cmd == KERNELS && kernelIr) add("--ir")
    }
}
