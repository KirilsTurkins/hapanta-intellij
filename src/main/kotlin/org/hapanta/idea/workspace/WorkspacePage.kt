package org.hapanta.idea.workspace

import com.intellij.execution.ExecutionException
import com.intellij.icons.AllIcons
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.Messages
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.ui.JBSplitter
import com.intellij.ui.components.JBScrollPane
import com.intellij.util.ui.JBUI
import org.hapanta.idea.execution.HapantaCommand
import org.hapanta.idea.execution.HapantaLauncher
import org.hapanta.idea.execution.SourceTargets
import org.hapanta.idea.execution.WorkspaceOptions
import org.hapanta.idea.language.HapantaFileType
import org.hapanta.idea.ui.DetailsPane
import org.hapanta.idea.ui.QueryPanel
import java.awt.BorderLayout
import java.nio.file.Path

internal class WorkspacePage(project: Project) : QueryPanel<Workspace>(project, "Reading workspace") {
    private val tree = WorkspaceTree { openFile(it) }
    private val details = DetailsPane()
    private val queries = WorkspaceQueries(project)
    private var workspace: Workspace? = null
    @Volatile
    private var location: Path? = initialDirectory()

    init {
        tree.addTreeSelectionListener { select() }
        add(JBSplitter(true, "Hapanta.Workspace.Split", 0.6f).apply {
            firstComponent = JBScrollPane(tree).apply { border = JBUI.Borders.empty() }
            secondComponent = details
        }, BorderLayout.CENTER)
    }

    private fun initialDirectory(): Path? {
        val source = FileEditorManager.getInstance(project).selectedFiles.firstOrNull {
            it.isInLocalFileSystem && it.fileType === HapantaFileType
        }
        return source?.parent?.toNioPath() ?: project.basePath?.let(Path::of)
    }

    fun follow(file: VirtualFile?) {
        val parent = file?.parent ?: return
        if (!parent.isInLocalFileSystem) return
        val root = generateSequence(parent) { it.parent }.firstOrNull { it.findChild(SourceTargets.WORKSPACE) != null }
            ?: return
        val next = root.toNioPath()
        if (next != location) {
            location = next
            if (next != workspace?.manifest?.parent) invalidateData()
        }
    }

    override fun query(): Workspace {
        val directory = location ?: throw ExecutionException("Open a folder with a workspace.hap file.")
        return queries.load(directory)
    }

    override fun display(result: Workspace) {
        workspace = result
        location = result.manifest.parent
        tree.display(result)
        status.text = summary(result)
    }

    override fun showProblem(message: String) {
        workspace = null
        tree.clear()
        details.show("Workspace unavailable") { paragraph(message) }
    }

    private fun select() {
        selection.cancel()
        val selected = tree.selected ?: return
        val current = workspace ?: return
        val manifest = current.manifest
        status.text = summary(current)
        fun launch(command: HapantaCommand, options: WorkspaceOptions = WorkspaceOptions()) =
            HapantaLauncher.start(project, command, manifest, options = options)

        details.show(selected.title, selected.subtitle) {
            when (val item = selected.subject) {
                is Workspace -> {
                    link("Verify") { launch(HapantaCommand.VERIFY) }
                    link("Test") { launch(HapantaCommand.TEST) }
                    link("Build") { launch(HapantaCommand.BUILD) }
                    link("Plan") { launch(HapantaCommand.BUILD, WorkspaceOptions(plan = true)) }
                    if (item.libraries.isNotEmpty()) link("Restore locked") { launch(HapantaCommand.FETCH) }
                    item.readme?.let { link("Setup guide") { openFile(it) } }
                    paragraph(manifest.toString())
                }

                is Target -> {
                    link("Preview plan") {
                        launch(HapantaCommand.TASK, WorkspaceOptions(task = item.name, plan = true))
                    }
                    link("Run target", AllIcons.Actions.Execute) {
                        if (!item.requiresAllowRun || confirmLaunch(item)) {
                            val options = WorkspaceOptions(task = item.name, allowRun = item.requiresAllowRun)
                            launch(HapantaCommand.TASK, options)
                        }
                    }
                    describeTarget(item)
                }

                is Member -> {
                    if (item.development?.operations?.isNotEmpty() == true) {
                        link("Local development") { tree.selectDevelopment() }
                    }
                    if (item.entry != null) {
                        link("Run", AllIcons.Actions.Execute) {
                            HapantaLauncher.start(project, HapantaCommand.RUN, item.directory)
                        }
                        link("Debug", AllIcons.Actions.StartDebugger) {
                            HapantaLauncher.start(project, HapantaCommand.RUN, item.directory, debug = true)
                        }
                        link("Inspect resources") { inspectResources(item) }
                    }
                    val options = WorkspaceOptions(member = item.name)
                    link("Check") { launch(HapantaCommand.CHECK, options) }
                    if (item.tests != null) link("Test") {
                        HapantaLauncher.start(project, HapantaCommand.TEST, item.directory)
                    }
                    link("Build") { launch(HapantaCommand.BUILD, options) }
                    field("Entry", item.entry)
                    field("Tests", item.tests)
                    field("Development grants", item.development?.grants?.joinToString())
                    for ((alias, packageName) in item.needs) field(alias, packageName)
                    paragraph(item.directory.toString())
                }

                is DevelopmentProfile -> {
                    field("Grants", item.grants.joinToString())
                    field("Rights", item.rights.joinToString())
                    paragraph("Review each command before running it. Keep state/ private.")
                    for (operation in item.operations) {
                        link("${operation.title}…") { DevelopmentDialog(project, item, operation).show() }
                    }
                    current.readme?.let { link("Setup guide") { openFile(it) } }
                }

                is Library -> {
                    link("Restore locked") { launch(HapantaCommand.FETCH) }
                    paragraph(item.release)
                }

                is Profile -> {
                    link("Preview plan") {
                        launch(HapantaCommand.BUILD, WorkspaceOptions(profile = item.name, plan = true))
                    }
                    link("Verify") { launch(HapantaCommand.VERIFY, WorkspaceOptions(profile = item.name)) }
                    field("Base", item.base)
                    field("CPU", item.cpu)
                }

                null -> selected.file?.let { paragraph(it.toString()) }
            }
            selected.file?.let { path -> link("Open source") { openFile(path) } }
        }
    }

    private fun summary(data: Workspace): String {
        fun count(size: Int, name: String, plural: String = "${name}s") = "$size " + if (size == 1) name else plural
        return listOf(
            count(data.members.size, "package"), count(data.tasks.size, "target"),
            count(data.libraries.size, "dependency", "dependencies"),
        ).joinToString("  ·  ")
    }

    private fun inspectResources(member: Member) {
        inspect("Checking resources", { queries.resources(member) }) { resources ->
            tree.displayResources(member, resources)
            status.text = when (resources.size) {
                0 -> "No resources declared"
                1 -> "1 resource verified"
                else -> "${resources.size} resources verified"
            }
        }
    }

    private fun DetailsPane.describeTarget(target: Target) {
        paragraph(target.description)
        field("Packages", target.packages.joinToString())
        field("Depends on", target.depends.joinToString())
        field("Profile", target.profile)
        field("Arguments", target.arguments.joinToString(" "))
        field("Application", target.applicationId)
        field("Version", target.version)
        if (target.requiresAllowRun) paragraph("Requires permission to launch programs.")
    }

    private fun confirmLaunch(target: Target): Boolean = Messages.showOkCancelDialog(
        project,
        "“${target.name}” can launch programs with workspace grants. Preview the plan to see its prerequisites.",
        "Allow Workspace Programs?", "Allow and Run", "Cancel", Messages.getWarningIcon(),
    ) == Messages.OK
}
