package org.hapanta.idea.smoke

import com.intellij.openapi.application.EDT
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.ui.components.JBList
import com.intellij.ui.components.JBTextField
import com.intellij.ui.dsl.builder.panel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.hapanta.idea.archive.ArchiveEditor
import org.hapanta.idea.archive.ArchiveFileType
import org.hapanta.idea.archive.ArchiveItem
import org.hapanta.idea.execution.HapantaCommand
import org.hapanta.idea.execution.HapantaConfigurationType
import org.hapanta.idea.execution.HapantaRunConfiguration
import org.hapanta.idea.toolchain.HapantaToolchain
import java.nio.file.Files
import java.nio.file.Path
import javax.swing.JTextPane

internal suspend fun IdeFixture.checkArchives() {
    val source = Files.createDirectory(directory.resolve("numbers"))
    Files.writeString(source.resolve("package.hap"), """⟨name: "studio/numbers", exposes: ["math"]⟩""" + "\n")
    Files.writeString(source.resolve("math.hap"), "Double n ⇐ n × 2\n")
    val library = directory.resolve("numbers.hlib")
    val application = directory.resolve("Studio.hir")
    fun compile(kind: HapantaCommand, source: Path, output: Path) {
        val factory = HapantaConfigurationType.factory
        val configuration = factory.createTemplateConfiguration(project) as HapantaRunConfiguration
        configuration.settings.command = kind
        configuration.settings.source = source.toString()
        configuration.settings.output = output.toString()
        configuration.settings.version = "1.0"
        configuration.settings.applicationId = "org.hapanta.studio"
        configuration.checkConfiguration()
        val launch = configuration.launch()
        val command = HapantaToolchain.command(project, launch.directory, launch.parameters())
        HapantaToolchain.capture(command, 30_000)
    }
    compile(HapantaCommand.LIBRARY, source, library)
    compile(HapantaCommand.PACK, directory.resolve("main.hap"), application)
    val fs = LocalFileSystem.getInstance()
    val other = Files.writeString(directory.resolve("another.hir"), "other textual intermediate representation")
    check(fs.refreshAndFindFileByNioFile(other)?.fileType !== ArchiveFileType)
    for (path in listOf(library, application)) {
        val file = checkNotNull(fs.refreshAndFindFileByNioFile(path))
        check(file.fileType === ArchiveFileType) { "Unexpected file type for $file: ${file.fileType}" }
        withContext(Dispatchers.EDT) {
            val manager = FileEditorManager.getInstance(project)
            val editor = manager.openAndSelect<ArchiveEditor>(file)
            val panel = editor.component
            val list = panel.child<JBList<*>>()
            until { list.model.size >= 2 }
            val text = panel.child<JTextPane>()
            if (path == library) {
                check("studio/numbers" in text.text)
                panel.child<JBTextField>().text = "math public"
                check((list.selectedValue as ArchiveItem).title == "math")
                check("SHA-256" in text.text)
            } else {
                check("Unsigned development release" in text.text && "org.hapanta.studio" in text.text)
                render(panel, "release", 880, 480)
            }
            manager.closeFile(file)
        }
    }
    println("Library and release editors displayed validated inventory and left unrelated .hir text alone")
}
