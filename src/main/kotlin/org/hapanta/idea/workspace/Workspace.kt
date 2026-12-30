package org.hapanta.idea.workspace

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.nio.file.Path

internal sealed interface WorkspaceSubject

internal data class Member(
    val name: String,
    val directory: Path,
    val entry: String?,
    val tests: String?,
    val exposes: List<String>,
    val needs: Map<String, String>,
    val development: DevelopmentProfile? = null,
) : WorkspaceSubject

internal data class Target(
    val name: String,
    val description: String,
    val action: String,
    val packages: List<String>,
    val depends: List<String>,
    val profile: String?,
    val requiresAllowRun: Boolean,
    val arguments: List<String>,
    val version: String?,
    val applicationId: String?,
) : WorkspaceSubject

internal data class Library(val name: String, val version: String, val release: String) : WorkspaceSubject
internal data class Profile(val name: String, val base: String, val cpu: String) : WorkspaceSubject
internal data class Resource(val name: String, val relative: String, val file: Path)

internal data class Workspace(
    val manifest: Path,
    val members: List<Member>,
    val tasks: List<Target>,
    val libraries: List<Library>,
    val profiles: List<Profile>,
    val readme: Path? = null,
) : WorkspaceSubject {
    /** Hapanta 1's workspace JSON omits development profiles. Join only to reported packages. */
    fun withDevelopment(source: String): Workspace {
        val profiles = DevelopmentProfile.parse(manifest, source)
        return copy(members = members.map { it.copy(development = profiles[it.directory]) })
    }

    companion object {
        fun parse(json: String): Workspace {
            val root = JsonParser.parseString(json).asJsonObject
            require(root["schema"]?.asInt == 1) { "Unsupported Hapanta workspace report." }
            require(root["ok"]?.asBoolean == true) { root["error"]?.asString ?: "Cannot read this workspace." }
            return Workspace(
                Path.of(root["workspace"].asString),
                root.rows("packages").map { row ->
                    Member(
                        row["name"].asString, Path.of(row["directory"].asString),
                        row["entry"]?.asString, row["tests"]?.asString, row.strings("exposes"),
                        row.getAsJsonObject("needs").entrySet().associate { it.key to it.value.asString },
                    )
                },
                root.rows("tasks").map { row ->
                    Target(
                        row["name"].asString, row["description"]?.asString.orEmpty(), row["action"].asString,
                        row.strings("packages"), row.strings("depends"), row["profile"]?.asString,
                        row["requiresAllowRun"]?.asBoolean == true,
                        row.strings("args"), row["version"]?.asString, row["id"]?.asString,
                    )
                },
                root.rows("libraries").map { row ->
                    Library(row["name"].asString, row["version"].asString, row["release"].asString)
                },
                root.rows("profiles").map { row ->
                    Profile(row["name"].asString, row["base"].asString, row["cpu"].asString)
                },
            )
        }

        private fun JsonObject.rows(name: String) = getAsJsonArray(name).map { it.asJsonObject }
        private fun JsonObject.strings(name: String) = getAsJsonArray(name)?.map { it.asString }.orEmpty()
    }
}
