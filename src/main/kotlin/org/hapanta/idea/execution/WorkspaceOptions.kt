package org.hapanta.idea.execution

/** Shared by the workspace browser and named run configurations. */
internal data class WorkspaceOptions(
    val task: String = "",
    val profile: String = "",
    val member: String = "",
    val jobs: String = "",
    val plan: Boolean = false,
    val allowRun: Boolean = false,
    val keepGoing: Boolean = false,
    val dependents: Boolean = false,
    val offline: Boolean = false,
    val runArguments: List<String> = emptyList(),
    val runGrants: List<String> = emptyList(),
) {
    fun validate(command: HapantaCommand) {
        if (command == HapantaCommand.FETCH) return
        require(command != HapantaCommand.TASK || task.isNotBlank()) { "Enter a workspace target name." }
        require(!dependents || member.isNotBlank()) { "Select a package to include its dependents." }
        if (command == HapantaCommand.CLEAN_PLAN) return
        require(jobs.isBlank() || jobs == "auto" || jobs.toIntOrNull() in 1..64) {
            "Jobs must be auto or a number from 1 to 64."
        }
    }

    fun flags(command: HapantaCommand, noOptimize: Boolean): List<String> = buildList {
        val target = command == HapantaCommand.TASK
        val clean = command == HapantaCommand.CLEAN_PLAN
        val canRun = target && !plan && allowRun
        if (target) addAll(listOf("--target", task))
        if (plan || clean) add("--plan")
        if (profile.isNotBlank()) addAll(listOf("--profile", profile))
        if (member.isNotBlank()) {
            addAll(listOf("--package", member))
            if (dependents) add("--dependents")
        }
        if (clean) return@buildList
        if (jobs.isNotBlank()) addAll(listOf("--jobs", jobs))
        if (keepGoing) add("--keep-going")
        if (noOptimize) add("--no-opt")
        // A plan cannot run programs or forward arguments, even from a previously saved configuration.
        if (canRun) {
            add("--allow-run")
            runGrants.forEach { addAll(listOf("--grant", it)) }
            if (runArguments.isNotEmpty()) {
                add("--")
                addAll(runArguments)
            }
        }
    }
}
