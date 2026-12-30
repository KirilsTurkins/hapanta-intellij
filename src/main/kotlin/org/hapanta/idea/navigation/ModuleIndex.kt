package org.hapanta.idea.navigation

import com.intellij.util.indexing.DataIndexer
import com.intellij.util.indexing.DefaultFileTypeSpecificInputFilter
import com.intellij.util.indexing.FileBasedIndexExtension
import com.intellij.util.indexing.FileContent
import com.intellij.util.indexing.ID
import com.intellij.util.io.DataExternalizer
import com.intellij.util.io.DataInputOutputUtil.readINT
import com.intellij.util.io.DataInputOutputUtil.writeINT
import com.intellij.util.io.EnumeratorStringDescriptor
import org.hapanta.idea.language.HapantaFileType
import org.hapanta.idea.language.HeadingKind
import org.hapanta.idea.language.ModuleHeadings
import java.io.DataInput
import java.io.DataOutput

internal data class SymbolSite(val offset: Int, val line: Int, val kind: HeadingKind)

/** One key per name, with all overload locations. Indexing performs no tool calls or project lookups. */
internal class ModuleIndex : FileBasedIndexExtension<String, List<SymbolSite>>() {
    override fun getName() = ID_KEY
    override fun getVersion() = 1
    override fun dependsOnFileContent() = true
    override fun getInputFilter() = DefaultFileTypeSpecificInputFilter(HapantaFileType)
    override fun getKeyDescriptor() = EnumeratorStringDescriptor.INSTANCE
    override fun getValueExternalizer(): DataExternalizer<List<SymbolSite>> = Sites

    override fun getIndexer() = DataIndexer<String, List<SymbolSite>, FileContent> { content ->
        val symbols = mutableMapOf<String, MutableList<SymbolSite>>()
        ModuleHeadings.scan(content.contentAsText) { heading ->
            if (heading.name.length in 1..1024) {
                val sites = symbols.getOrPut(heading.name) { mutableListOf() }
                sites.add(SymbolSite(heading.offset, heading.line, heading.kind))
            }
        }
        symbols
    }

    private object Sites : DataExternalizer<List<SymbolSite>> {
        override fun save(out: DataOutput, sites: List<SymbolSite>) {
            writeINT(out, sites.size)
            for (site in sites) {
                writeINT(out, site.offset)
                writeINT(out, site.line)
                out.writeByte(site.kind.ordinal)
            }
        }

        override fun read(input: DataInput) = List(readINT(input)) {
            SymbolSite(readINT(input), readINT(input), HeadingKind.entries[input.readUnsignedByte()])
        }
    }

    companion object {
        val ID_KEY = ID.create<String, List<SymbolSite>>("org.hapanta.idea.navigation.ModuleIndex")
    }
}
