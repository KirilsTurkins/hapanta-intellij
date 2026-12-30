package org.hapanta.idea.smoke

import com.intellij.execution.configurations.ConfigurationTypeUtil
import com.intellij.execution.runners.ProgramRunner
import com.intellij.ide.impl.OpenProjectTask
import com.intellij.ide.impl.ProjectUtil
import com.intellij.ide.trustedProjects.TrustedProjects
import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.openapi.application.ApplicationInfo
import com.intellij.openapi.application.EDT
import com.intellij.openapi.application.ModernApplicationStarter
import com.intellij.openapi.application.ex.ApplicationManagerEx
import com.intellij.openapi.application.readAction
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileTypes.FileTypeManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ex.ProjectManagerEx
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.PsiManager
import com.intellij.xdebugger.breakpoints.XBreakpointType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.hapanta.idea.debug.HapantaDebugArguments
import org.hapanta.idea.debug.HapantaLineBreakpoint
import org.hapanta.idea.execution.HapantaConfigurationType
import org.hapanta.idea.execution.HapantaRunConfiguration
import org.hapanta.idea.formatting.HapantaFormattingService
import org.hapanta.idea.glyphs.glyphAt
import org.hapanta.idea.language.HapantaFileType
import org.hapanta.idea.lsp.HapantaLsp
import org.hapanta.idea.settings.HapantaSettings
import org.hapanta.idea.toolchain.HapantaToolchain
import org.jdom.Element
import java.nio.file.Files
import java.nio.file.Path

/** Registered by the sibling test plugin only. No smoke code is shipped in the distribution. */
class HapantaSmokeStarter : ModernApplicationStarter() {
    override suspend fun start(args: List<String>) {
        val root = Path.of(args.last())
        try {
            PropertiesComponent.getInstance().setValue(
                "experimental.ui.onboarding.proposed.version",
                ApplicationInfo.getInstance().build.asStringWithoutProductCodeAndSnapshot(),
            )
            val directory = Files.createTempDirectory(root, "sample-")
            val file =
                Files.writeString(directory.resolve("main.hap"), "answer ← 6 × 7\n⎕ std.io.console.Print answer\n")
            TrustedProjects.setProjectTrusted(directory, true)
            val manager = ProjectManagerEx.getInstanceEx()
            val project = checkNotNull(ProjectUtil.openOrImportAsync(directory, OpenProjectTask {}))
            try {
                val source = checkNotNull(LocalFileSystem.getInstance().refreshAndFindFileByNioFile(file))
                registrations(project, source)
                checkRunner(project, file)
                checkTools(project, file)
                ExecutionChecks(project, directory).testResults()
                val debugger = DebuggerChecks(project, directory)
                debugger.stepping()
                debugger.example()
                val fixture = IdeFixture(project, directory, root.resolve("screenshots"))
                fixture.createDesktop()
                LanguageServerChecks(project).run(source)
                fixture.checkForms()
                fixture.checkToolWindow()
                SymbolChecks.run(project, directory)
                fixture.checkProjectUsages()
                fixture.checkSharedRename()
                fixture.checkEditor()
                fixture.checkArchives()
                fixture.checkBackend()
            } finally {
                try {
                    endSession(project)
                } finally {
                    manager.forceCloseProjectAsync(project)
                }
            }
            println("HAPANTA_IDE_CHECKS_PASSED")
            Files.writeString(root.resolve("result.txt"), "HAPANTA_IDE_CHECKS_PASSED\n")
            ApplicationManagerEx.getApplicationEx().exit(true, true, 0)
        } catch (error: Throwable) {
            Files.writeString(root.resolve("result.txt"), error.stackTraceToString())
            error.printStackTrace()
            ApplicationManagerEx.getApplicationEx().exit(true, true, 1)
        }
    }

    private suspend fun endSession(project: Project) {
        withContext(Dispatchers.EDT) {
            HapantaSettings.get(project).copy(languageServer = false).save(project)
            val manager = FileEditorManager.getInstance(project)
            manager.openFiles.forEach(manager::closeFile)
        }
        HapantaLsp.restart(project).join()
        withTimeout(15_000) {
            while (ProcessHandle.current().descendants().use { children ->
                    children.anyMatch { child ->
                        child.info().command().map { Path.of(it).fileName.toString().startsWith("hapanta") }
                            .orElse(false)
                    }
                }) delay(100)
        }
    }

    private suspend fun registrations(project: Project, source: VirtualFile) {
        check(FileTypeManager.getInstance().getFileTypeByExtension("hap") === HapantaFileType)
        check(FileTypeManager.getInstance().getFileTypeByFileName("workspace.lock") === HapantaFileType)
        for (id in listOf("Run", "Test", "Debug", "Check", "Lint", "Verify", "SearchGlyphs", "NewFile")) {
            checkNotNull(ActionManager.getInstance().getAction("Hapanta.$id")) { "Missing action $id" }
        }
        checkNotNull(XBreakpointType.EXTENSION_POINT_NAME.findExtension(HapantaLineBreakpoint::class.java))
        readAction {
            val psi = checkNotNull(PsiManager.getInstance(project).findFile(source))
            check(psi.glyphAt(psi.text.indexOf('×'))?.spelling == "×")
            check(psi.glyphAt(psi.text.indexOf("Print")) == null)
        }
        println("Hapanta associations, actions, PSI and documentation passed")
    }

    private fun checkRunner(project: Project, file: Path) {
        val type = ConfigurationTypeUtil.findConfigurationType(HapantaConfigurationType::class.java)
        val factory = type.configurationFactories.single()

        fun template() = factory.createTemplateConfiguration(project) as HapantaRunConfiguration
        val run = template()
        run.settings.source = file.toString()
        run.checkConfiguration()
        checkNotNull(ProgramRunner.getRunner("Run", run))
        checkNotNull(ProgramRunner.getRunner("Debug", run))
        check(HapantaDebugArguments().getLaunchArguments(project, run).arguments["program"] == file.toString())
        run.settings.arguments = "\"one argument\" two"
        val state = Element("configuration")
        run.writeExternal(state)
        val restored = template()
        restored.readExternal(state)
        check(restored.launch().arguments == listOf("one argument", "two"))
        check(restored.launch().target == file)
        println("Run, Debug and configuration persistence passed")
    }

    private fun checkTools(project: Project, file: Path) {
        val command = HapantaToolchain.command(project, file.parent, listOf("run", file.toString()))
        check(HapantaToolchain.capture(command, 30_000).stdout.trim() == "42")
        val original = Files.readString(file)
        val formatted = HapantaFormattingService.format(project, "x ← 1\n\n\ny ← 2")
        check(formatted == "x ← 1\n\ny ← 2\n") { formatted }
        check(Files.readString(file) == original)
        println("Native execution and isolated formatting passed")
    }
}
