package org.hapanta.idea.library

import com.intellij.icons.AllIcons
import org.hapanta.idea.library.LibrarySection.*
import org.hapanta.idea.ui.DetailsPane
import java.nio.file.Path

internal class LibraryDetails(
    private val open: (Path, Int) -> Unit,
    private val browse: (LibrarySection, String) -> Unit,
    private val copy: (String) -> Unit,
    private val trace: (StandardSymbol) -> Unit,
) {
    val pane = DetailsPane()

    fun show(entry: LibraryItem, bindings: NativeBindings? = null) {
        when (entry) {
            is StandardSymbol -> symbol(entry, bindings)
            is StandardModule -> pane.show(entry.title, entry.owner) {
                field("Public members", entry.members.toString())
                paragraph(entry.introduction)
                source(entry)
                link("Symbols") { browse(SYMBOLS, entry.title + ".") }
                link("Package") { browse(PACKAGES, entry.owner) }
                copyName(entry.title)
            }

            is StandardPackage -> pane.show(entry.name, "Standard package") {
                field("Modules", entry.modules.joinToString())
                if (entry.dependencies.isNotEmpty()) paragraph("Dependencies")
                entry.dependencies.forEach { (alias, name) -> field(alias, name) }
                source(entry)
                link("Modules") { browse(MODULES, entry.name) }
                link("Helpers") { browse(HELPERS, entry.name + "/") }
                copyName(entry.name)
            }

            is StandardHelper -> pane.show(entry.title, entry.subtitle) {
                paragraph("Internal helper for the standard library.")
                field("Used by", entry.callers.joinToString())
                source(entry)
                link("Package") { browse(PACKAGES, entry.name.substringBeforeLast('/')) }
            }
        }
    }

    private fun symbol(symbol: StandardSymbol, bindings: NativeBindings?) {
        val metadata = listOf(symbol.role, symbol.effect, symbol.implementation, "Edition ${symbol.edition}")
        pane.show(symbol.qualifiedName, metadata.joinToString("  ·  ")) {
            signature(symbol.signature)
            if (bindings != null) {
                paragraph(bindings.calls.joinToString().ifEmpty { "No native calls" })
                for (site in bindings.declarations) {
                    link(site.file.fileName.toString(), AllIcons.Actions.EditSource) { open(site.file, site.line) }
                }
            }
            paragraph(symbol.documentation)
            source(symbol)
            link("Module") { browse(MODULES, symbol.module) }
            if (bindings == null) link("Bindings") { trace(symbol) }
            copyName(symbol.qualifiedName)
        }
    }

    private fun DetailsPane.source(item: LibraryItem) {
        link("Open source", AllIcons.Actions.EditSource) { open(item.file, item.line) }
    }

    private fun DetailsPane.copyName(name: String) {
        link("Copy name", AllIcons.Actions.Copy) { copy(name) }
    }
}
