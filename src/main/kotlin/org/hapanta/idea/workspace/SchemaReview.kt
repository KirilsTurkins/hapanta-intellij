package org.hapanta.idea.workspace

import com.google.gson.JsonParser
import com.google.gson.JsonSyntaxException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path

/** Recognize the released backend starter's report. Other change.hap programs can print arbitrary text. */
internal data class SchemaReview(
    val previous: Long,
    val version: Long,
    val steps: List<String>,
    val destructive: Boolean,
    val lock: String,
    val rollback: String,
    val checksum: String,
) {
    /** Another plan from the terminal may have replaced the marker since this dialog opened. */
    fun checkMarker(directory: Path) {
        val state = directory.resolve("state")
        val control = state.resolve("control")
        val marker = control.resolve("review.json")
        check(
            Files.isDirectory(state, NOFOLLOW_LINKS) && Files.isDirectory(control, NOFOLLOW_LINKS) &&
                    Files.isRegularFile(marker, NOFOLLOW_LINKS) && Files.size(marker) <= 1024 &&
                    Files.readString(marker).trim() == "\"$checksum\"",
        ) { "The saved review has changed. Close this window and plan the schema again." }
    }

    companion object {
        private val digest = Regex("[0-9a-f]{64}")

        fun parse(report: String): SchemaReview? {
            val json = try {
                JsonParser.parseString(report)
            } catch (_: JsonSyntaxException) {
                return null
            }
            if (!json.isJsonObject) return null
            val data = json.asJsonObject
            fun text(name: String) = data[name]?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
            fun number(name: String) = data[name]?.takeIf { it.isJsonPrimitive }?.asString?.toLongOrNull()
            val destructive = data["destructive"]?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }
            val steps = data["steps"]?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
            return SchemaReview(
                previous = number("previous") ?: return null,
                version = number("version") ?: return null,
                steps = steps.map {
                    if (!it.isJsonPrimitive || !it.asJsonPrimitive.isString) return null
                    it.asString
                },
                destructive = destructive?.asBoolean ?: return null,
                lock = text("lock") ?: return null,
                rollback = text("rollback") ?: return null,
                checksum = text("checksum")?.takeIf(digest::matches) ?: return null,
            )
        }
    }
}
