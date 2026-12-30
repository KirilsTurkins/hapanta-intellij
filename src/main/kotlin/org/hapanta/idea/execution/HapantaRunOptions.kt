package org.hapanta.idea.execution

import com.intellij.execution.configurations.RunConfigurationOptions
import com.intellij.util.execution.ParametersListUtil
import java.nio.file.Files
import java.nio.file.Path

/** IDEA persistence boundary. File paths and quoted text become typed options here, before launch. */
internal class HapantaRunOptions : RunConfigurationOptions() {
    var command by enum(HapantaCommand.RUN)
    var source by string()
    var cwd by string()
    var arguments by string()
    var grants by string()
    var stdin by string()
    var output by string()
    var stopOnEntry by property(true)
    var timings by property(false)
    var noOptimize by property(false)
    var beforeIr by property(false)
    var denied by string()
    var peer by string()
    var resources by string()
    var instructions by enum(InstructionSet.HOST)
    var debugBuild by property(false)
    var debugMap by string()
    var testEntry by property(false)
    var gpu by enum(GpuMode.AUTOMATIC)
    var deployment by enum(Deployment.DEFAULT)
    var allowUnsigned by property(false)
    var kernelIr by property(false)

    var profile by string()
    var task by string()
    var member by string()
    var jobs by string()
    var plan by property(false)
    var allowRun by property(false)
    var keepGoing by property(false)
    var dependents by property(false)
    var offline by property(false)
    var taskArguments by string()
    var taskGrants by string()

    var version by string()
    var applicationId by string()
    var projectRoles by property(false)
    var requiredRoles by string()
    var optionalRoles by string()
    var notices by string()
    var archiveResources by string()
    var sourceMap by string()

    fun setWorkspace(options: WorkspaceOptions) {
        task = options.task
        plan = options.plan
        allowRun = options.allowRun
        member = options.member
        profile = options.profile
        jobs = options.jobs
        dependents = options.dependents
        keepGoing = options.keepGoing
        offline = options.offline
        taskArguments = ParametersListUtil.join(options.runArguments)
        taskGrants = ParametersListUtil.join(options.runGrants)
    }

    private fun workspaceOptions() = WorkspaceOptions(
        task = task.orEmpty(), profile = profile.orEmpty(), member = member.orEmpty(), jobs = jobs.orEmpty(),
        plan = plan, allowRun = allowRun, keepGoing = keepGoing, dependents = dependents, offline = offline,
        runArguments = tokens(taskArguments), runGrants = tokens(taskGrants),
    )

    fun target(projectRoot: Path): Path {
        require(!source.isNullOrBlank()) { "Select a Hapanta source file, package directory or workspace.hap." }
        return SourceTargets.explicit(command, projectRoot.resolve(source.orEmpty()).normalize())
    }

    fun resolve(projectRoot: Path): Launch {
        val target = target(projectRoot)
        val scope = CommandTarget(command, target.toString(), testEntry, debugBuild)
        val directory = relative(projectRoot, cwd) ?: if (Files.isDirectory(target)) target else target.parent
        val buildOutput = if (scope.output) relative(directory, output) else null
        return Launch(
            command, target, directory,
            arguments = tokens(arguments),
            grants = tokens(grants),
            input = if (command == HapantaCommand.RUN) relative(directory, stdin) else null,
            output = buildOutput,
            stopOnEntry = stopOnEntry,
            timings = timings,
            noOptimize = noOptimize,
            beforeIr = beforeIr,
            options = workspaceOptions(),
            native = NativeOptions(
                denied = tokens(denied), peer = if (scope.development) relative(directory, peer) else null,
                resources = tokens(resources), instructions = instructions, debugBuild = debugBuild,
                debugMap = if (scope.debugBuild) relative(directory, debugMap) else null,
                tests = testEntry, gpu = gpu, deployment = deployment,
                allowUnsigned = allowUnsigned, kernelIr = kernelIr,
            ),
            archive = ArchiveOptions(
                version = version.orEmpty(), applicationId = applicationId.orEmpty(), projectRoles = projectRoles,
                required = tokens(requiredRoles), optional = tokens(optionalRoles),
                notices = tokens(notices), resources = tokens(archiveResources),
                sourceMap = if (command == HapantaCommand.PACK) relative(directory, sourceMap) else null,
            ),
        )
    }

    fun targetScope() = CommandTarget(command, source.orEmpty(), testEntry, debugBuild)

    private fun relative(directory: Path, path: String?) =
        path?.takeIf(String::isNotBlank)?.let { directory.resolve(it).normalize() }

    private fun tokens(text: String?): List<String> = ParametersListUtil.parse(text.orEmpty())
}
