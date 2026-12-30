package org.hapanta.idea.archive

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** Read only the CLI's validated inventory. The plugin never opens or executes a payload. */
internal data class ArchiveReport(val overview: ArchiveItem, val contents: List<ArchiveItem>) {
    fun search(query: String): List<ArchiveItem> {
        if (query.isBlank()) return listOf(overview) + contents
        val words = query.lowercase().split(Regex("\\s+"))
        return contents.filter { item -> words.all(item.searchable::contains) }
    }

    companion object {
        fun parse(json: String, kind: ArchiveKind): ArchiveReport {
            val root = JsonParser.parseString(json).asJsonObject
            return when (kind) {
                ArchiveKind.LIBRARY -> library(root)
                ArchiveKind.APPLICATION -> application(root)
            }
        }

        private fun library(root: JsonObject): ArchiveReport {
            require(root["schema"]?.asInt == 1) { "Unsupported Hapanta library report." }
            require(root["ok"]?.asBoolean == true) { root["error"]?.asString ?: "Cannot inspect this library." }
            val packages = root.rows("packages")
            val dependencies = root.rows("libraries")
            val overview = ArchiveItem(
                root.text("name"), "Source library", root.text("sha256"),
                mapOf(
                    "Version" to root.text("version"),
                    "Size" to "${root.text("bytes")} bytes",
                    "Packages" to packages.size.toString(),
                    "Dependencies" to dependencies.size.toString(),
                    "Public modules" to packages.single { it["root"].asBoolean }.names("exposes"),
                ),
            )
            val items = buildList {
                for (pkg in packages) {
                    val packageName = pkg.text("name")
                    val aliases = pkg.getAsJsonObject("needs").entrySet().associate { it.key to it.value.asString }
                    add(
                        ArchiveItem(
                            packageName, if (pkg["root"].asBoolean) "Root package" else "Package",
                            fields = mapOf("Exposes" to pkg.names("exposes")) + aliases.mapKeys { "Alias ${it.key}" },
                        )
                    )
                    for (module in pkg.rows("modules")) {
                        val visibility = if (module["public"].asBoolean) "Public" else "Private"
                        add(
                            ArchiveItem(
                                module.text("name"), "$visibility module", module.text("sha256"),
                                mapOf("Package" to packageName, "Size" to "${module.text("bytes")} bytes"),
                            )
                        )
                    }
                }
                for (pin in dependencies) {
                    add(
                        ArchiveItem(
                            pin.text("name"), "Pinned dependency", pin["sha256"]?.asString,
                            mapOf("Version" to pin.text("version"), "Release" to pin.text("release")),
                        )
                    )
                }
            }
            return ArchiveReport(overview, items)
        }

        private fun application(root: JsonObject): ArchiveReport {
            require(root["format"]?.asInt == 2) { "Unsupported Hapanta release report." }
            val publisher = root.text("publisher").ifBlank { "Unsigned development release" }
            val modules = root.rows("modules")
            val resources = root.rows("resources")
            val overview = ArchiveItem(
                root.text("id"), "Portable application", root.text("identity"),
                mapOf(
                    "Version" to root.text("version"),
                    "Publisher" to publisher,
                    "Producer" to root.text("producer"),
                    "Required roles" to root.names("required"),
                    "Optional roles" to root.names("optional"),
                    "External dependencies" to root.names("external"),
                    "Modules" to modules.size.toString(),
                    "Resources" to resources.size.toString(),
                    "Notices" to "${root.text("noticeBytes")} bytes",
                    "Entry point" to if (root["entry"].asBoolean) "Main" else "Top-level statements",
                    "Transactional queue" to if (root["outbox"].asBoolean) "Required" else "No",
                    "Edition" to root.text("edition"),
                ),
                digestTitle = "Release identity",
            )
            val items = buildList {
                for (module in modules) {
                    val version = module["version"]?.asString
                    add(
                        ArchiveItem(
                            module.text("module"), "Module", module.text("digest"),
                            if (version == null) emptyMap() else mapOf("Version" to version),
                        )
                    )
                }
                for (resource in resources) {
                    add(
                        ArchiveItem(
                            resource.text("name"), "Resource", resource.text("digest"),
                            mapOf("Size" to "${resource.text("size")} bytes"),
                        )
                    )
                }
            }
            return ArchiveReport(overview, items)
        }

        private fun JsonObject.text(name: String) =
            requireNotNull(get(name)) { "Missing $name in archive report." }.asString

        private fun JsonObject.rows(name: String) = getAsJsonArray(name).map { it.asJsonObject }
        private fun JsonObject.names(name: String) =
            getAsJsonArray(name).joinToString { it.asString }.ifBlank { "None" }
    }
}

internal data class ArchiveItem(
    val title: String,
    val category: String,
    val digest: String? = null,
    val fields: Map<String, String> = emptyMap(),
    val digestTitle: String = "SHA-256",
) {
    val searchable = listOfNotNull(title, category, digest, fields["Package"]).joinToString(" ").lowercase()
}

internal enum class ArchiveKind(val extension: String, val command: String) {
    LIBRARY("hlib", "inspect-library"),
    APPLICATION("hir", "inspect-release"),
    ;

    companion object {
        fun forExtension(extension: String?) = entries.firstOrNull { it.extension.equals(extension, ignoreCase = true) }
    }
}
