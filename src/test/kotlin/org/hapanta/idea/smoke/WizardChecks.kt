package org.hapanta.idea.smoke

import com.intellij.ide.util.projectWizard.WizardContext
import com.intellij.ide.wizard.NewProjectWizardBaseStep
import com.intellij.ide.wizard.RootNewProjectWizardStep
import com.intellij.ide.wizard.language.LanguageGeneratorNewProjectWizard
import com.intellij.openapi.application.EDT
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.ui.dsl.builder.panel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.hapanta.idea.execution.CurrentFileAction
import org.hapanta.idea.project.Starter
import org.hapanta.idea.workspace.DevelopmentDialog
import org.hapanta.idea.workspace.DevelopmentOperation
import org.hapanta.idea.workspace.DevelopmentProfile
import org.hapanta.idea.workspace.WorkspaceTree
import java.nio.file.Files
import javax.swing.JTextPane

private suspend fun IdeFixture.createStarter(name: String, starter: Starter): VirtualFile {
    val root = directory.resolve(name)
    Files.createDirectories(root.resolve(".idea"))
    return withContext(Dispatchers.EDT) {
        val lifetime = Disposer.newDisposable()
        try {
            val wizard = LanguageGeneratorNewProjectWizard.EP_NAME.extensionList.single { it.name == "Hapanta" }
            val parent = NewProjectWizardBaseStep(RootNewProjectWizardStep(WizardContext(null, lifetime)))
            parent.path = directory.toString()
            parent.name = name
            val step = wizard.createStep(parent)
            val form = panel { step.setupUI(this) }
            form.child<ComboBox<*>>().selectedItem = starter
            if (starter == Starter.DESKTOP) render(form, "wizard", 620)
            step.setupProject(project)
        } finally {
            Disposer.dispose(lifetime)
        }
        val manager = FileEditorManager.getInstance(project)
        until { manager.selectedFiles.firstOrNull()?.toNioPath() == root.resolve("main.hap") }
        val source = manager.selectedFiles.first()
        check(manager.openFiles.any { it.toNioPath() == root.resolve("README.md") })
        val index = ProjectFileIndex.getInstance(project)
        val module = index.getModuleForFile(source)
        check(module?.name == name) { "Wrong module for generated main.hap: $module" }
        val state = checkNotNull(source.parent.findChild("state"))
        check(index.isExcluded(state) == (starter == Starter.BACKEND)) { "Wrong exclusion for $starter" }
        source.parent
    }
}

internal suspend fun IdeFixture.createDesktop() {
    val directory = createStarter("studio", Starter.DESKTOP)
    withContext(Dispatchers.EDT) {
        check(CurrentFileAction.Run().contextFile(directory) == directory)
        check(CurrentFileAction.Verify().contextFile(directory)?.name == "workspace.hap")
        check(CurrentFileAction.Plan().contextFile(checkNotNull(directory.findChild("views")))?.parent == directory)
        check(CurrentFileAction.Run().contextFile(checkNotNull(directory.findChild("workspace.hap"))) == null)
    }
    println("The project wizard created a desktop workspace, registered its module and opened main.hap")
}

internal suspend fun IdeFixture.checkBackend() {
    val backend = createStarter("service", Starter.BACKEND)
    val marker = backend.toNioPath().resolve("state/control/review.json")
    withContext(Dispatchers.EDT) {
        val window = checkNotNull(ToolWindowManager.getInstance(project).getToolWindow("Hapanta"))
        window.show()
        val manager = window.contentManager
        val workspace = manager.contents.first()
        manager.setSelectedContent(workspace)
        val tree = workspace.component.child<WorkspaceTree>()
        fun service() = (0 until tree.rowCount).find {
            tree.getPathForRow(it).lastPathComponent.toString() == "local/service"
        }
        until { service() != null }
        tree.setSelectionRow(checkNotNull(service()))
        workspace.component.link("Local development").doClick()
        val profile = tree.selected?.subject as DevelopmentProfile
        check(profile.directory == backend.toNioPath())
        check(workspace.component.link("Enroll My Account…").isEnabled)
        check(workspace.component.link("Plan Schema…").isEnabled)
        render(workspace.component, "backend", 400, 610)
        val dialog = DevelopmentDialog(project, profile, DevelopmentOperation.PLAN)
        try {
            check(Files.notExists(marker))
            val pane = dialog.rootPane
            check(pane.defaultButton.text == "Plan Schema")
            pane.defaultButton.doClick()
            until { pane.defaultButton.text != "Plan Schema" }
            val report = pane.child<JTextPane>().text
            check("create table users" in report && Files.isRegularFile(marker)) { report }
            check(pane.defaultButton.text.startsWith("Apply Migration"))
            render(pane, "review", 550, 385)
        } finally {
            dialog.disposeIfNeeded()
            window.hide()
        }
    }
    println("Private backend state is excluded and the schema plan was shown without applying it")
}
