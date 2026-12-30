package org.hapanta.idea.smoke

import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.application.EDT
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBTextField
import com.intellij.ui.treeStructure.Tree
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.hapanta.idea.library.LibraryPage
import org.hapanta.idea.library.LibrarySection
import org.hapanta.idea.library.ShowInLibrary
import org.hapanta.idea.library.StandardHelper
import org.hapanta.idea.library.StandardSymbol
import javax.swing.JTextPane

internal suspend fun IdeFixture.checkToolWindow() {
    withContext(Dispatchers.EDT) {
        val window = checkNotNull(ToolWindowManager.getInstance(project).getToolWindow("Hapanta"))
        window.show()
        val manager = window.contentManager
        check(manager.contents.map { it.displayName } == listOf("Workspace", "Standard Library"))
        val workspace = manager.contents.first()
        manager.setSelectedContent(workspace)
        val tree = workspace.component.child<Tree>()
        until { tree.rowCount > 3 }
        fun findNode(name: String) = (0 until tree.rowCount).find {
            tree.getPathForRow(it).lastPathComponent.toString() == name
        }
        tree.setSelectionRow(checkNotNull(findNode("build-debug")))
        check("headless" in workspace.component.child<JTextPane>().text)
        render(workspace.component, "workspace", 384, 574)
        tree.setSelectionRow(checkNotNull(findNode("local/studio")))
        workspace.component.link("Inspect resources").doClick()
        until { findNode("icon") != null }
        tree.setSelectionRow(checkNotNull(findNode("icon")))
        check("app-icon.svg" in workspace.component.child<JTextPane>().text)

        val library = manager.contents.last()
        manager.setSelectedContent(library)
        val list = library.component.child<JBList<*>>()
        until { list.model.size > 1000 }
        val page = library.component as LibraryPage
        val source = checkNotNull(FileEditorManager.getInstance(project).selectedTextEditor)
        val command = ActionManager.getInstance().getAction("Hapanta.ShowInLibrary") as ShowInLibrary
        fun lookupAt(segment: String) {
            val offset = source.document.text.indexOf("std.ui.Run") + "std.ui.Run".indexOf(segment)
            source.caretModel.moveToOffset(offset)
            val name = checkNotNull(command.standardName(psi(source), source))
            page.focusSearch(name)
        }
        lookupAt("ui")
        check("Build interface descriptions" in page.child<JTextPane>().text)
        lookupAt("Run")
        check("window grant" in page.child<JTextPane>().text)
        library.component.child<JBTextField>().text = "std.ui.r"
        list.selectedIndex = (0 until list.model.size).first {
            (list.model.getElementAt(it) as StandardSymbol).qualifiedName == "std.ui.Run"
        }
        list.ensureIndexIsVisible(list.selectedIndex)
        render(library.component, "library", 384, 574)
        render(library.component, "library-narrow", 277, 530)
        library.component.link("Bindings").doClick()
        until { "native.window.Open" in library.component.child<JTextPane>().text }
        check(library.component.link("native_window.cpp").isEnabled)
        render(library.component, "bindings", 395, 630)
        // A response for the old selection must never replace a new symbol.
        library.component.child<JBTextField>().text = "std.io.console.Print"
        library.component.link("Bindings").doClick()
        library.component.child<JBTextField>().text = "std.bytes.Hex"
        library.component.link("Bindings").doClick()
        until { "No native calls" in library.component.child<JTextPane>().text }
        check("std.bytes.Hex" in library.component.child<JTextPane>().text)
        page.browse(LibrarySection.SYMBOLS, "std.ui.Run")
        page.link("Module").doClick()
        check("Build interface descriptions" in page.child<JTextPane>().text)
        render(page, "modules", 396, 586)
        page.link("Package").doClick()
        check("hapanta/ui/views" in page.child<JTextPane>().text && "Dependencies" in page.child<JTextPane>().text)
        render(page, "packages", 396, 586)
        page.link("Helpers").doClick()
        withTimeout(95_000) {
            while (list.selectedValue !is StandardHelper) delay(100)
        }
        check("Used by" in page.child<JTextPane>().text)
        render(page, "helpers", 396, 586)
        page.link("Package").doClick()
        page.link("Modules").doClick()
        check(list.model.size == 2) { list.model.size }
        page.link("Symbols").doClick()
        check(list.selectedValue is StandardSymbol)
        window.hide()
    }
    println("Workspace resources, library modules, packages, helper callers and native source links passed")
}
