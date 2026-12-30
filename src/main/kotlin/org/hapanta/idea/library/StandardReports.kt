package org.hapanta.idea.library

import java.nio.file.Path

/** Standard reports use two spaces between columns. Package rows have one column per dependency. */
internal class StandardReports(private val root: Path) {
    private val separator = Regex("""\s{2,}""")

    fun modules(report: String): List<StandardModule> = rows(report).map { columns ->
        val (name, owner, filename, count) = columns
        StandardModule(name, file(packagePath(owner) + "/" + filename), owner, count.toInt())
    }.toList()

    fun packages(report: String): List<StandardPackage> = rows(report).map { columns ->
        val (name, modules) = columns
        val dependencies = columns.drop(2).associate { it.substringBefore('=') to it.substringAfter('=') }
        StandardPackage(name, file(packagePath(name) + "/package.hap"), modules.split(','), dependencies)
    }.toList()

    fun helpers(report: String): List<StandardHelper> = rows(report).map { columns ->
        val (name, _, location, callers) = columns
        val line = location.substringAfterLast(':').toInt()
        require(line > 0) { "Invalid location for $name." }
        StandardHelper(name, file(location.substringBeforeLast(':')), line, callers.split(','))
    }.toList()

    private fun rows(text: String) = text.lineSequence().filter(String::isNotBlank).map { it.trim().split(separator) }

    private fun packagePath(name: String): String {
        require(name.startsWith("hapanta/")) { "Unknown standard package $name." }
        return "packages/" + name.removePrefix("hapanta/")
    }

    private fun file(path: String): Path {
        val file = root.resolve(path).normalize()
        require(file.startsWith(root.resolve("packages")) && file.fileName.toString().endsWith(".hap")) {
            "Unexpected path in a standard library report."
        }
        return file
    }
}
