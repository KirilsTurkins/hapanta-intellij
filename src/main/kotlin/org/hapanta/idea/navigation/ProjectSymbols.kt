package org.hapanta.idea.navigation

import com.intellij.icons.AllIcons
import com.intellij.navigation.ChooseByNameContributorEx
import com.intellij.navigation.ItemPresentation
import com.intellij.navigation.NavigationItem
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.util.Processor
import com.intellij.util.indexing.FileBasedIndex
import com.intellij.util.indexing.FindSymbolParameters
import com.intellij.util.indexing.IdFilter
import org.hapanta.idea.language.HeadingKind
import javax.swing.Icon

internal class ProjectSymbols : ChooseByNameContributorEx {
    override fun processNames(processor: Processor<in String>, scope: GlobalSearchScope, filter: IdFilter?) {
        FileBasedIndex.getInstance().processAllKeys(ModuleIndex.ID_KEY, processor, scope, filter)
    }

    override fun processElementsWithName(
        name: String,
        processor: Processor<in NavigationItem>,
        parameters: FindSymbolParameters,
    ) {
        // A consumer may resolve PSI using a different index. Leave the index callback first.
        val matches = mutableListOf<Item>()
        FileBasedIndex.getInstance().processValues(ModuleIndex.ID_KEY, name, null, { file, sites ->
            ProgressManager.checkCanceled()
            sites.mapTo(matches) { Item(parameters.project, file, name, it) }
            true
        }, parameters.searchScope, parameters.idFilter)
        for (match in matches) {
            ProgressManager.checkCanceled()
            if (!processor.process(match)) break
        }
    }

    private data class Item(
        val project: Project,
        val file: VirtualFile,
        val symbol: String,
        val site: SymbolSite,
    ) : NavigationItem, ItemPresentation {
        override fun getName() = symbol
        override fun getPresentation() = this
        override fun getPresentableText() = symbol
        override fun getLocationString(): String {
            val relative = project.basePath?.let { file.path.removePrefix("$it/") } ?: file.name
            return "$relative:${site.line}"
        }

        override fun getIcon(unused: Boolean): Icon = when (site.kind) {
            HeadingKind.TEST -> AllIcons.RunConfigurations.TestState.Run
            HeadingKind.VALUE -> AllIcons.Nodes.Variable
            HeadingKind.VERB -> AllIcons.Nodes.Function
        }

        override fun canNavigate() = !project.isDisposed && file.isValid
        override fun canNavigateToSource() = canNavigate()
        override fun navigate(requestFocus: Boolean) {
            if (canNavigate()) OpenFileDescriptor(project, file, site.offset).navigate(requestFocus)
        }
    }
}
