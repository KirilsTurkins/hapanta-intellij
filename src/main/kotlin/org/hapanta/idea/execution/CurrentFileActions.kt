package org.hapanta.idea.execution

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.project.DumbAwareAction
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.util.concurrency.AppExecutorUtil
import org.hapanta.idea.language.isHapantaSource
import java.nio.file.Path

internal abstract class CurrentFileAction(
    private val command: HapantaCommand,
    private val debug: Boolean = false,
    private val plan: Boolean = false,
) : DumbAwareAction() {
    override fun getActionUpdateThread() = ActionUpdateThread.BGT

    override fun update(event: AnActionEvent) {
        val file = event.getData(CommonDataKeys.VIRTUAL_FILE)
        event.presentation.isEnabledAndVisible = event.project != null && file != null && contextFile(file) != null
        if (command == HapantaCommand.LINT && file?.isDirectory == true) event.presentation.text = "Lint Directory"
    }

    /** Resolve menu availability in the VFS, without repeatedly reading manifests on disk. */
    internal fun contextFile(file: VirtualFile): VirtualFile? {
        if (!file.isInLocalFileSystem) return null
        val source = when {
            !file.isDirectory -> file.takeIf { it.isHapantaSource() } ?: return null
            file.findChild(SourceTargets.PACKAGE) != null -> file
            else -> file.findChild(SourceTargets.WORKSPACE) ?: return null
        }
        if (command.requiresWorkspace || plan) {
            val parent = if (source.isDirectory) source else source.parent
            return generateSequence(parent) { it.parent }
                .mapNotNull { it.findChild(SourceTargets.WORKSPACE) }
                .firstOrNull()
        }
        val isWorkspace = source.name == SourceTargets.WORKSPACE
        if (isWorkspace && !command.supportsWorkspace && !command.operatesOnManifest) return null
        return if (file.isDirectory && command.operatesOnManifest) file else source
    }

    override fun actionPerformed(event: AnActionEvent) {
        val project = event.project ?: return
        val file = contextFile(event.getData(CommonDataKeys.VIRTUAL_FILE) ?: return) ?: return
        ReadAction.nonBlocking<Path?> { file.contextTarget(project, command) }
            .expireWith(project)
            .finishOnUiThread(ModalityState.defaultModalityState()) { target ->
                if (target == null) {
                    Messages.showInfoMessage(project, "Open a file in a Hapanta workspace.", "Hapanta")
                } else {
                    HapantaLauncher.start(project, command, target, debug, WorkspaceOptions(plan = plan))
                }
            }
            .submit(AppExecutorUtil.getAppExecutorService())
    }

    class Run : CurrentFileAction(HapantaCommand.RUN)
    class Debug : CurrentFileAction(HapantaCommand.RUN, debug = true)
    class Check : CurrentFileAction(HapantaCommand.CHECK)
    class Build : CurrentFileAction(HapantaCommand.BUILD)
    class Test : CurrentFileAction(HapantaCommand.TEST)
    class Integration : CurrentFileAction(HapantaCommand.INTEGRATION)
    class Explain : CurrentFileAction(HapantaCommand.EXPLAIN)
    class Lint : CurrentFileAction(HapantaCommand.LINT)
    class CheckFormatting : CurrentFileAction(HapantaCommand.FORMAT_CHECK)
    class ShowImports : CurrentFileAction(HapantaCommand.STANDARD_USED)
    class ShowBindings : CurrentFileAction(HapantaCommand.BINDINGS)
    class Verify : CurrentFileAction(HapantaCommand.VERIFY)
    class Plan : CurrentFileAction(HapantaCommand.BUILD, plan = true)
    class Fetch : CurrentFileAction(HapantaCommand.FETCH)
    class PreviewClean : CurrentFileAction(HapantaCommand.CLEAN_PLAN)
}
