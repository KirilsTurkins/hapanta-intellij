package org.hapanta.idea.smoke

import com.intellij.navigation.ChooseByNameContributor
import com.intellij.navigation.NavigationItem
import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.smartReadAction
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.util.indexing.FindSymbolParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.hapanta.idea.navigation.ProjectSymbols
import java.nio.file.Files
import java.nio.file.Path

internal object SymbolChecks {
    suspend fun run(project: Project, directory: Path) {
        val text = """
            ⍝ Reads samples.
            IndexReading ratio∷ℚ ⇐ ratio ÷ 3
            IndexReading n∷ℤ ⇐ n × 2

            "Reads an unopened sample" ⊨
                6 = IndexReading 3
        """.trimIndent() + "\n"
        val path = Files.writeString(directory.resolve("studio/ledger.hap"), text)
        val file = checkNotNull(LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path))
        val editors = FileEditorManager.getInstance(project)
        val target = smartReadAction(project) {
            check(!editors.isFileOpen(file))
            val symbols = checkNotNull(ChooseByNameContributor.SYMBOL_EP_NAME.findExtension(ProjectSymbols::class.java))
            val scope = GlobalSearchScope.projectScope(project)
            val names = mutableSetOf<String>()
            symbols.processNames({ names.add(it); true }, scope, null)
            check("IndexReading" in names && "Reads an unopened sample" in names) { names }
            val items = mutableListOf<NavigationItem>()
            val pattern = FindSymbolParameters.wrap("IndexReading", scope)
            symbols.processElementsWithName("IndexReading", { items.add(it) }, pattern)
            check(items.size == 2 && items.all { it.canNavigateToSource() })
            items.single { it.presentation?.locationString?.endsWith("ledger.hap:3") == true }
        }
        withContext(Dispatchers.EDT) {
            target.navigate(true)
            withTimeout(10_000) {
                while (editors.selectedFiles.firstOrNull() != file ||
                    editors.selectedTextEditor?.caretModel?.offset != text.indexOf("IndexReading n")
                ) delay(100)
            }
            editors.closeFile(file)
        }
        println("Navigate to Symbol found unopened tests and both overloads, then opened the selected declaration")
    }
}
