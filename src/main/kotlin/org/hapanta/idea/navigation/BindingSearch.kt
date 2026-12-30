package org.hapanta.idea.navigation

import com.google.gson.JsonObject
import org.hapanta.idea.analysis.InspectionReports
import org.hapanta.idea.analysis.SourceText
import org.hapanta.idea.analysis.Span

internal data class Occurrence(val line: Int, val column: Int, val width: Int) {
    fun spanIn(source: SourceText) = source.at(line, column, width, utf16 = true)
}

internal class FileMatches {
    val reads = mutableListOf<Occurrence>()
    var definesBinding = false
    var hasDiagnostics = false
}

/** A spelling narrows the candidate set. Only the compiler's binding key establishes identity. */
internal class BindingSearch private constructor(
    val key: String,
    val shared: Boolean,
    val origin: FileMatches,
) {
    fun matches(json: String, count: Int): List<FileMatches> {
        val files = List(count) { FileMatches() }
        val reports = InspectionReports.read(json, setOf("references", "diagnostics")) { index, table, row ->
            require(index in files.indices) { "Unexpected Hapanta search response." }
            val file = files[index]
            if (table == "diagnostics") {
                file.hasDiagnostics = true
            } else if (row["key"].asString == key) {
                if (row["declaration"].asBoolean) file.definesBinding = true
                else file.reads.add(row.occurrence())
            }
        }
        require(reports == count) { "Incomplete Hapanta search response." }
        return files
    }

    companion object {
        private fun JsonObject.occurrence() = Occurrence(
            get("line").asInt, get("utf16Column").asInt, get("utf16Width").asInt,
        )

        fun select(json: String, source: SourceText, selection: Span): BindingSearch {
            val name = source.text.substring(selection.start, selection.end)
            val candidates = mutableMapOf<String, Boolean>()
            val declarations = mutableSetOf<String>()
            val reads = mutableMapOf<String, MutableList<Occurrence>>()
            val origin = FileMatches()
            var selected = ""
            val tables = setOf("references", "symbols", "diagnostics")
            val reports = InspectionReports.read(json, tables) { _, table, row ->
                when (table) {
                    "diagnostics" -> origin.hasDiagnostics = true
                    "symbols" -> if (row["name"].asString == name && row["role"].asString != "module") {
                        candidates[row["binding"].asString] = row["shared"].asBoolean
                    }

                    "references" -> {
                        val site = row.occurrence()
                        val key = row["key"].asString
                        if (site.spanIn(source) == selection) selected = key
                        if (row["declaration"].asBoolean) declarations.add(key)
                        else reads.getOrPut(key) { mutableListOf() }.add(site)
                    }
                }
            }
            require(reports == 1 && selected.isNotBlank() && selected in candidates) {
                "Place the caret on a declared name or a reference the compiler can resolve."
            }
            origin.reads.addAll(reads[selected].orEmpty())
            origin.definesBinding = selected in declarations
            return BindingSearch(selected, candidates.getValue(selected), origin)
        }
    }
}
