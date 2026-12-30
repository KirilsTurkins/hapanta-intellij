package org.hapanta.idea.toolchain

import com.intellij.execution.ExecutionException
import com.intellij.openapi.project.Project

/** A user-initiated probe. Selection and auto-discovery alone never execute a binary for validation. */
internal object InstallationReport {
    private val supported = Regex("""^Hapanta 1(?:\s|$)""")

    fun check(project: Project, path: String): List<String> {
        val kit = HapantaToolchain.resolve(project, path)
        fun run(vararg args: String): String {
            val command = HapantaToolchain.command(project, kit.compiler.parent, args.toList(), kit)
            return HapantaToolchain.capture(command, 5000).stdout.trim()
        }

        fun version(vararg prefix: String): String {
            val line = run(*prefix, "--version").lineSequence().first().take(120)
            return if (supported.containsMatchIn(line)) line else "Expected Hapanta 1, received $line"
        }

        return buildList {
            add(kit.compiler.toString())
            add(version())
            for (tool in CompanionTool.entries) {
                val detail = try {
                    if (kit.has(tool)) version(tool.command) else "Not installed"
                } catch (error: ExecutionException) {
                    error.message.orEmpty()
                }
                add("${tool.title}   $detail")
            }
            try {
                addAll(run("host").lineSequence().filter(String::isNotBlank).take(6))
            } catch (error: ExecutionException) {
                add("Host information unavailable. ${error.message}")
            }
        }
    }
}
