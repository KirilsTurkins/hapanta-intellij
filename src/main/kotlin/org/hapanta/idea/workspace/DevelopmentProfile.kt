package org.hapanta.idea.workspace

import org.hapanta.idea.manifest.Manifest
import org.hapanta.idea.manifest.ManifestFiles
import java.nio.file.Files
import java.nio.file.Path

/** Only package directories in the compiler's workspace report receive local actions. */
internal data class DevelopmentProfile(
    val manifest: Path,
    val directory: Path,
    val grants: List<String>,
    val rights: List<String>,
) : WorkspaceSubject {
    val operations: List<DevelopmentOperation>
        get() = buildList {
            if ("database" in grants || "queue" in grants) {
                add(DevelopmentOperation.PLAN)
                add(DevelopmentOperation.BACKUP)
            }
            if ("queue" in grants) add(DevelopmentOperation.JOBS)
            if ("identity" in grants) {
                add(DevelopmentOperation.ACCOUNTS)
                add(DevelopmentOperation.ENROLL)
                add(DevelopmentOperation.REVOKE)
            }
        }

    fun checkCurrent() {
        val current = parse(manifest, Files.readString(manifest))[directory]
        check(this == current) { "Development settings changed. Refresh the workspace before continuing." }
    }

    companion object {
        fun parse(manifest: Path, source: String): Map<Path, DevelopmentProfile> {
            val root = manifest.parent
            val records = Manifest.parse("workspace.hap", source).records("development")
            return buildMap {
                for (record in records) {
                    val member = record.value("member")
                    val directory = if (member == null) root else {
                        val path = ManifestFiles.relative("development", "member", member) ?: continue
                        root.resolve(path).parent
                    }

                    fun names(key: String) = record.entry(key)?.values.orEmpty().map { it.text }
                    put(directory, DevelopmentProfile(manifest, directory, names("grants"), names("rights")))
                }
            }
        }
    }
}

/** Interactive commands are never persisted as run configurations or executed when a view opens. */
internal enum class DevelopmentOperation(
    val title: String,
    val explanation: String,
    private val tool: String,
    private val verb: String,
) {
    PLAN(
        "Plan Schema", "Run change.hap with migration access. Save a review checksum in state/control.",
        "db", "plan",
    ),
    MIGRATE(
        "Apply Migration", "Run change.hap to apply the reviewed schema to state/data.hapdb.",
        "db", "migrate",
    ),
    BACKUP(
        "Back Up Database", "Run change.hap to write state/backup.hapdb and its manifest. Keep the checksum private.",
        "db", "backup",
    ),
    JOBS(
        "Inspect Jobs", "Run jobs.hap with operator access to the local queue.",
        "jobs", "inspect",
    ),
    ACCOUNTS(
        "List Accounts", "Display local account identifiers and access rights from state/accounts.json.",
        "account", "list",
    ),
    ENROLL(
        "Enroll My Account", "Grant your current operating system account the development rights shown here.",
        "account", "add",
    ),
    REVOKE(
        "Revoke My Enrollment", "Remove your operating system account from this project's development profile.",
        "account", "remove",
    ),
    ;

    val invocation get() = "hapanta $tool $verb ."

    fun arguments(directory: Path) = listOf(tool, verb, directory.toString())
}
