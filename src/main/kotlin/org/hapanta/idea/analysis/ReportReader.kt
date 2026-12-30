package org.hapanta.idea.analysis

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.nio.file.Path

/** Decode only the requested tables. The compiler's token and reference tables can be large. */
internal class ReportReader(private val file: Path, private val source: SourceText) {
    fun inspection(json: String, batch: Boolean): SourceAnalysis {
        val hints = mutableListOf<FormHint>()
        val parameters = mutableSetOf<Span>()
        val errors = mutableListOf<Finding>()
        val dependencies = mutableSetOf<Path>()
        visit(json, batch, setOf("diagnostics", "symbols"), dependencies) { table, row ->
            if (table == "diagnostics") {
                diagnostic(row)?.let(errors::add)
                return@visit
            }
            if (!sameFile(row)) return@visit
            val span = spanOf(row) ?: return@visit
            if (source.text.substring(span.start, span.end) != row.string("name")) return@visit
            when (row.string("role")) {
                "parameter" -> parameters.add(span)
                "value" -> {
                    val type = row.string("type")
                    if (type.isNotBlank() && type != "verb" && row.string("name") != "_") {
                        hints.add(FormHint(span.end, type + row.string("shape")))
                    }
                }
            }
        }
        return SourceAnalysis(hints, parameters, errors, dependencies)
    }

    /** Refactoring requires the complete table, including references to external definitions. */
    fun bindings(json: String): SourceBindings = readBindings(json, listOf(this)).single()

    private inner class BindingTable {
        private val symbols = mutableListOf<Declaration>()
        private val references = mutableListOf<Reference>()

        fun accept(table: String, row: JsonObject) {
            when (table) {
                "diagnostics" -> throw IllegalArgumentException("${file.fileName}: " + row.string("message"))
                "symbols" -> if (sameFile(row)) {
                    val span = requireNotNull(spanOf(row)) { "Invalid declaration location." }
                    val binding = row.string("binding")
                    val shared = row["shared"].asBoolean
                    symbols.add(Declaration(span, binding, row.string("name"), row.string("role"), shared))
                }

                "references" -> {
                    val span = requireNotNull(spanOf(row)) { "Invalid reference location." }
                    references.add(Reference(span, row.string("key"), row["declaration"].asBoolean))
                }
            }
        }

        fun result() = SourceBindings(symbols.sortedBy { it.span.start }, references.sortedBy { it.span.start })
    }

    fun lint(jsonLines: String): List<Finding> = jsonLines.lineSequence().mapNotNull { json ->
        if (json.isBlank()) return@mapNotNull null
        val row = JsonParser.parseString(json).asJsonObject
        if (!sameFile(row)) return@mapNotNull null
        val line = row.int("line") - 1
        val span = source.at(line, row.int("column") - 1, row.int("width"), false) ?: return@mapNotNull null
        Finding(span, line, row.string("code"), row.string("message"), row.string("severity") == "error")
    }.toList()

    private fun visit(
        json: String,
        batch: Boolean,
        tables: Set<String>,
        dependencies: MutableSet<Path>? = null,
        read: (String, JsonObject) -> Unit,
    ) {
        // Missing imports are dependencies too. Creating one must invalidate this report.
        val dependency: ((String) -> Unit)? = dependencies?.let { paths ->
            { path: String -> paths.add(file.parent.resolve(path).normalize()) }
        }
        val count = InspectionReports.read(json, tables, batch, dependency) { _, table, row -> read(table, row) }
        require(count == 1) { "Expected a single Hapanta source report." }
    }

    // Unlike symbol and reference rows, diagnostics give a scalar width only.
    // Match the language server's handling of diagnostics from an imported file.
    private fun diagnostic(row: JsonObject): Finding? {
        val own = sameFile(row)
        val line = if (own) row.int("line") else 0
        val column = if (own) row.int("column") else 0
        val width = if (own) row.int("width") else 1
        val span = source.at(line, column, width, utf16 = false) ?: return null
        val prefix = if (own) "" else row.string("file").substringAfterLast('/').substringAfterLast('\\') + ": "
        return Finding(span, line, row.string("stage"), prefix + row.string("message"), true)
    }

    private fun sameFile(row: JsonObject): Boolean {
        val name = row.string("file")
        if (name.isBlank()) return false
        return file.parent.resolve(name).normalize() == file
    }

    private fun spanOf(row: JsonObject) =
        source.at(row.int("line"), row.int("utf16Column"), row.int("utf16Width"), true)

    private fun JsonObject.string(key: String) = get(key)?.asString.orEmpty()
    private fun JsonObject.int(key: String) = get(key)?.asInt ?: -1

    companion object {
        fun readBindings(json: String, readers: List<ReportReader>): List<SourceBindings> {
            val tables = readers.map { it.BindingTable() }
            val names = setOf("diagnostics", "symbols", "references")
            val count = InspectionReports.read(json, names) { index, table, row ->
                require(index in tables.indices) { "Unexpected Hapanta binding report." }
                tables[index].accept(table, row)
            }
            require(count == tables.size) { "Incomplete Hapanta binding report." }
            return tables.map { it.result() }
        }
    }
}
