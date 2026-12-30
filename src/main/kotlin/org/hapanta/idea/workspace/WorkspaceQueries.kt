package org.hapanta.idea.workspace

import com.google.gson.JsonParser
import com.intellij.execution.ExecutionException
import com.intellij.openapi.project.Project
import org.hapanta.idea.manifest.ManifestFiles
import org.hapanta.idea.toolchain.HapantaToolchain
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path

internal class WorkspaceQueries(private val project: Project) {
    fun load(directory: Path): Workspace {
        val command = HapantaToolchain.command(project, directory, listOf("workspace", directory.toString(), "--json"))
        val result = HapantaToolchain.capture(command, accepted = setOf(0, 1))
        if (result.stdout.isBlank()) throw ExecutionException(result.stderr.trim())
        val workspace = Workspace.parse(result.stdout)
        val manifest = workspace.manifest
        val readme = manifest.resolveSibling("README.md").takeIf { Files.isRegularFile(it, NOFOLLOW_LINKS) }
        val source = if (Files.size(manifest) <= 1_048_576) Files.readString(manifest) else ""
        return workspace.withDevelopment(source).copy(readme = readme)
    }

    /** The resource inspector validates the files without launching the entry or loading its profile. */
    fun resources(member: Member): List<Resource> {
        val args = listOf("inspect", "--resources", member.directory.toString())
        val command = HapantaToolchain.command(project, member.directory, args)
        val report = JsonParser.parseString(HapantaToolchain.capture(command).stdout).asJsonObject
        return report.entrySet().map { (name, value) ->
            val relative = ManifestFiles.relative("resources", name, value.asString)
            requireNotNull(relative) { "Invalid local path for resource $name." }
            Resource(name, relative, member.directory.resolve(relative))
        }
    }
}
