package org.hapanta.idea.manifest

/** Fields are scoped to a record, so a task's "name" has different documentation from a package's. */
internal data class Field(
    val name: String,
    val help: String,
    val template: String = "\"\"",
    val choices: List<String> = emptyList(),
)

internal object ManifestSchema {
    val bases = listOf("release", "dev", "debug")
    private val grants = listOf(
        "analysis", "argv", "clock", "database", "debug", "exchange", "files", "gateway", "identity", "logger",
        "queue", "sink", "stdout", "system", "terminal", "timer", "window",
    )

    private val sections = mapOf(
        "package.hap" to listOf(
            Field("name", "Required package identity. Use the same spelling in other packages’ needs records."),
            Field("needs", "Map aliases to packages. The names std, native and here are reserved.", "⟨⟩"),
            Field("exposes", "Modules visible to other packages. Omit the .hap extension.", "[]"),
            Field("entry", "Application entry in the form module.Main. The module must export Main.", "\"main.Main\""),
            Field("tests", "Test module name without .hap. A tests.hap file is detected automatically.", "\"tests\""),
            Field("resources", "Map names to package-relative files in the application’s resources record.", "⟨⟩"),
        ),
        "workspace.hap" to listOf(
            Field("members", "Package directories relative to this workspace. The root package is implicit.", "[]"),
            Field("libraries", "Pin external packages to exact GitHub release assets.", "[⟨⟩]"),
            Field("development", "Capabilities for directory launches. Use a list for per-member profiles.", "⟨⟩"),
            Field("profiles", "Named build profiles with a base and optional CPU setting.", "[⟨⟩]"),
            Field("tasks", "Named build targets and their prerequisites. Aggregate targets can omit action.", "[⟨⟩]"),
        ),
        "profiles" to listOf(
            Field("name", "Unique profile name. The built-in profile names are reserved."),
            Field("base", "Built-in build profile to inherit. Defaults to release.", choices = bases),
            Field(
                "cpu", "Restrict instruction selection on the build host. Defaults to native.",
                choices = listOf("native", "scalar", "sse2", "max256")
            ),
        ),
        "tasks" to listOf(
            Field("name", "Unique target name starting with a lowercase ASCII letter."),
            Field("description", "A single line describing this target. Shown in the workspace browser."),
            Field(
                "action", "Operation to perform after all prerequisites succeed.",
                choices = listOf("check", "test", "build", "run", "library", "pack")
            ),
            Field("depends", "Prerequisites to complete first. Dependencies must be acyclic.", "[]"),
            Field("packages", "Local package names. Both run and pack require exactly one application.", "[]"),
            Field("profile", "Built-in or custom build profile for this target.", choices = bases),
            Field("args", "Arguments for a run target. Each element becomes a separate argument.", "[]"),
            Field("id", "Application identifier for a pack target."),
            Field("version", "Exact version of the application or library produced by this target."),
        ),
        "libraries" to listOf(
            Field("name", "Published package identity, such as acme/widgets."),
            Field("release", "HTTPS URL of the .hlib asset on an exact, versioned GitHub release."),
            Field("sha256", "Optional SHA-256 checksum of the release asset."),
        ),
        "development" to listOf(
            Field("member", "Relative package directory for a profile in a development list."),
            Field("grants", "Capabilities supplied to Main for a directory launch.", "[]", grants),
            Field(
                "files", "Working directory access. Requires the files grant.",
                choices = listOf("read:.", "replace:.", "rw:.", "manage:.")
            ),
            Field("rights", "Rights available to the development identity.", "[]"),
            Field("outbox", "Use a transactional outbox with database and queue grants.", choices = listOf("database")),
        ),
    )

    fun isManifest(name: String) = name == "package.hap" || name == "workspace.hap"

    fun fields(record: ManifestRecord): List<Field> {
        val fields = sections[record.section].orEmpty()
        if (record.section != "tasks") return fields
        val action = record.value("action") ?: return fields
        return fields.filter {
            when (it.name) {
                "id" -> action == "pack"
                "args" -> action == "run"
                "version" -> action == "library" || action == "pack"
                else -> true
            }
        }
    }

    fun field(section: String, key: String) = sections[section]?.find { it.name == key }
}
