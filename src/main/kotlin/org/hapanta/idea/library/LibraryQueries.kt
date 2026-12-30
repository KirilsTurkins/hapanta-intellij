package org.hapanta.idea.library

import com.intellij.execution.ExecutionException
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import org.hapanta.idea.toolchain.HapantaToolchain
import org.hapanta.idea.toolchain.Installation
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/** Read only the selected installation. Native reports are generated on demand for a single member. */
internal class LibraryQueries(private val project: Project) {
    fun catalog(): LibraryCatalog {
        val kit = HapantaToolchain.resolve(project)
        val root = kit.compiler.parent.resolve("standard")
        val reports = StandardReports(root)
        val symbols = StandardSymbol.parse(root, standard(kit))
        if (symbols.isEmpty()) throw ExecutionException("No standard library symbols were found in this installation.")
        return documentation(
            LibraryCatalog(
                symbols,
                reports.modules(standard(kit, "--modules")),
                reports.packages(standard(kit, "--packages")),
            )
        )
    }

    fun helpers(): List<StandardHelper> {
        val kit = HapantaToolchain.resolve(project)
        val reports = StandardReports(kit.compiler.parent.resolve("standard"))
        return reports.helpers(standard(kit, "--helpers", timeout = 90_000))
    }

    private fun standard(kit: Installation, vararg args: String, timeout: Int = 30_000): String {
        val command = HapantaToolchain.command(project, kit.compiler.parent, listOf("standard", *args), kit)
        return HapantaToolchain.capture(command, timeout).stdout
    }

    private fun documentation(catalog: LibraryCatalog): LibraryCatalog {
        val introductions = mutableMapOf<Path, String>()
        // Read each source once, retaining only the public comments and signatures.
        val symbols = catalog.symbols.groupBy { it.file }.flatMap { (file, rows) ->
            ProgressManager.checkCanceled()
            try {
                val lines = Files.readAllLines(file)
                introductions[file] = lines.takeWhile { it.startsWith("⍝") }
                    .joinToString(" ") { it.drop(1).trim() }
                rows.map { it.withDocumentation(lines) }
            } catch (_: IOException) {
                rows
            }
        }.sortedBy { it.qualifiedName }
        val modules = catalog.modules.map { it.copy(introduction = introductions[it.file].orEmpty()) }
        return catalog.copy(symbols = symbols, modules = modules)
    }

    fun bindings(name: String): NativeBindings {
        val kit = HapantaToolchain.resolve(project)
        val root = kit.compiler.parent
        val calls = NativeBindings.calls(name, standard(kit, "--bindings", name))
        if (calls.isEmpty()) return NativeBindings(calls, emptyList())

        // Some providers are reached through other modules. The CLI has no direct source in this case.
        val command = HapantaToolchain.command(project, root, listOf("source", name, "--native"), kit)
        val source = HapantaToolchain.capture(command, accepted = setOf(0, 1))
        val sites = if (source.exitCode == 0) NativeBindings.sites(root.resolve("standard/native"), source.stdout)
        else emptyList()
        return NativeBindings(calls, sites)
    }
}
