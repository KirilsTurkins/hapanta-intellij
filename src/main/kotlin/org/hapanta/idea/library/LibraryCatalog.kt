package org.hapanta.idea.library

import java.nio.file.Path

internal enum class LibrarySection(private val label: String) {
    SYMBOLS("Symbols"), MODULES("Modules"), PACKAGES("Packages"), HELPERS("Helpers");

    override fun toString() = label
}

internal sealed interface LibraryItem {
    val title: String
    val subtitle: String
    val searchable: String
    val file: Path
    val line: Int get() = 1

    fun matches(words: List<String>) = words.all(searchable::contains)

    fun rank(query: String): Int = when {
        title.equals(query, true) -> 0
        title.startsWith(query, true) -> 1
        title.contains(query, true) -> 2
        else -> 3
    }
}

internal data class LibraryCatalog(
    val symbols: List<StandardSymbol>,
    val modules: List<StandardModule>,
    val packages: List<StandardPackage>,
    val helpers: List<StandardHelper>? = null,
) {
    fun items(section: LibrarySection): List<LibraryItem> = when (section) {
        LibrarySection.SYMBOLS -> symbols
        LibrarySection.MODULES -> modules
        LibrarySection.PACKAGES -> packages
        LibrarySection.HELPERS -> helpers.orEmpty()
    }
}

internal data class StandardModule(
    override val title: String,
    override val file: Path,
    val owner: String,
    val members: Int,
    val introduction: String = "",
) : LibraryItem {
    override val subtitle = owner.removePrefix("hapanta/")
    override val searchable = "$title $owner ${file.fileName} $introduction".lowercase()
}

internal data class StandardPackage(
    val name: String,
    override val file: Path,
    val modules: List<String>,
    val dependencies: Map<String, String>,
) : LibraryItem {
    override val title = name.removePrefix("hapanta/")
    override val subtitle = ""
    override val searchable = "$name ${modules.joinToString()} $dependencies".lowercase()
}

internal data class StandardHelper(
    val name: String,
    override val file: Path,
    override val line: Int,
    val callers: List<String>,
) : LibraryItem {
    override val title = name.substringAfterLast('.')
    override val subtitle = name.removePrefix("hapanta/").substringBeforeLast('.')
    override val searchable = "$name ${callers.joinToString()}".lowercase()
}
