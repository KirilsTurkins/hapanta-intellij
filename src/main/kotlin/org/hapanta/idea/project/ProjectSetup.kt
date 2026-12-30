package org.hapanta.idea.project

import com.intellij.ide.util.projectWizard.ModuleBuilder
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.fileEditor.OpenFileDescriptor
import com.intellij.openapi.module.ModuleType
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ModifiableRootModel
import com.intellij.openapi.util.io.FileUtil
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtilCore
import org.hapanta.idea.toolchain.HapantaToolchain
import java.nio.file.Path

internal object ProjectSetup {
    fun createModule(project: Project, root: Path, moduleName: String, starter: Starter) {
        val path = FileUtil.toSystemIndependentName(root.toString())
        val builder = object : ModuleBuilder() {
            override fun getModuleType() = ModuleType.EMPTY

            override fun setupRootModel(model: ModifiableRootModel) {
                val url = VfsUtilCore.pathToUrl(path)
                val entry = model.addContentEntry(url)
                entry.addExcludeFolder("$url/.hapanta")
                // In the desktop template, state/ is a source package.
                if (starter == Starter.BACKEND) entry.addExcludeFolder("$url/state")
            }
        }
        builder.name = moduleName
        builder.contentEntryPath = path
        builder.moduleFilePath = "$path/.idea/$moduleName.iml"
        builder.commit(project)
    }

    fun populate(project: Project, root: Path, starter: Starter) {
        object : Task.Backgroundable(project, "Creating Hapanta workspace", true) {
            override fun run(indicator: ProgressIndicator) {
                StarterGenerator.generate(root, starter) { directory, arguments ->
                    val command = HapantaToolchain.command(project, directory, arguments)
                    HapantaToolchain.capture(command, 60_000)
                    indicator.checkCanceled()
                }
                LocalFileSystem.getInstance().refreshAndFindFileByNioFile(root)?.refresh(false, true)
            }

            override fun onSuccess() {
                if (project.isDisposed) return
                val files = LocalFileSystem.getInstance()
                fun open(name: String, focus: Boolean) {
                    val file = files.findFileByNioFile(root.resolve(name)) ?: return
                    OpenFileDescriptor(project, file).navigate(focus)
                }
                open("README.md", focus = false)
                open("main.hap", focus = true)
            }

            override fun onThrowable(error: Throwable) {
                NotificationGroupManager.getInstance().getNotificationGroup("Hapanta")
                    .createNotification(
                        "Cannot create the Hapanta workspace", error.message.orEmpty(), NotificationType.ERROR,
                    )
                    .notify(project)
            }
        }.queue()
    }
}
