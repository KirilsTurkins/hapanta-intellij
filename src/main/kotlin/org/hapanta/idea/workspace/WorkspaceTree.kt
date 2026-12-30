package org.hapanta.idea.workspace

import com.intellij.icons.AllIcons
import com.intellij.ui.ColoredTreeCellRenderer
import com.intellij.ui.SimpleTextAttributes
import com.intellij.ui.TreeSpeedSearch
import com.intellij.ui.treeStructure.Tree
import org.hapanta.idea.language.HapantaIcons
import org.hapanta.idea.manifest.ManifestSchema
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.nio.file.Path
import javax.swing.Icon
import javax.swing.JTree
import javax.swing.KeyStroke
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeModel
import javax.swing.tree.TreePath

internal class WorkspaceTree(private val open: (Path) -> Unit) : Tree() {
    data class Item(
        val title: String,
        val subtitle: String,
        val icon: Icon,
        val subject: WorkspaceSubject? = null,
        val file: Path? = null,
    ) {
        override fun toString() = title
    }

    val selected get() = (lastSelectedPathComponent as? DefaultMutableTreeNode)?.userObject as? Item

    init {
        isRootVisible = true
        showsRootHandles = true
        setCellRenderer(Renderer())
        model = DefaultTreeModel(null)
        emptyText.text = "Open a Hapanta workspace"
        getAccessibleContext().accessibleName = "Hapanta workspace"
        TreeSpeedSearch.installOn(this)
        addMouseListener(object : MouseAdapter() {
            override fun mouseClicked(event: MouseEvent) {
                if (event.clickCount == 2 && getPathForLocation(event.x, event.y) != null) selected?.file?.let(open)
            }
        })
        val enter = KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0)
        registerKeyboardAction({ selected?.file?.let(open) }, enter, WHEN_FOCUSED)
    }

    fun display(workspace: Workspace) {
        val directory = workspace.manifest.parent
        val root = DefaultMutableTreeNode(
            Item(
                directory.fileName.toString(), "Workspace",
                HapantaIcons.workspace, workspace, workspace.manifest
            )
        )
        val tasks = root.section("Targets", workspace.tasks.size)
        for (task in workspace.tasks) {
            tasks.add(DefaultMutableTreeNode(Item(task.name, task.action, AllIcons.Actions.Execute, task)))
        }
        val packages = root.section("Packages", workspace.members.size)
        workspace.members.forEach { packages.add(member(it)) }
        val libraries = root.section("Dependencies", workspace.libraries.size)
        for (library in workspace.libraries) {
            libraries.add(DefaultMutableTreeNode(Item(library.name, library.version, HapantaIcons.manifest, library)))
        }
        val profiles = root.section("Profiles", ManifestSchema.bases.size + workspace.profiles.size)
        val builtins = ManifestSchema.bases.map { Profile(it, it, "native") }
        for (profile in builtins + workspace.profiles) {
            profiles.add(DefaultMutableTreeNode(Item(profile.name, profile.cpu, AllIcons.General.Settings, profile)))
        }

        val previous = selectionPath?.path?.map(Any::toString)
        model = DefaultTreeModel(root)
        expandPath(TreePath(root.path))
        if (tasks.parent != null) expandPath(TreePath(tasks.path))
        if (packages.parent != null) expandPath(TreePath(packages.path))
        val node = previous?.let { names ->
            root.depthFirstEnumeration().asSequence().filterIsInstance<DefaultMutableTreeNode>()
                .firstOrNull { it.path.map(Any::toString) == names }
        }
        selectionPath = TreePath((node ?: root).path)
    }

    fun clear() {
        model = DefaultTreeModel(null)
    }

    fun selectDevelopment() {
        val parent = lastSelectedPathComponent as? DefaultMutableTreeNode ?: return
        val node = parent.children().asSequence().filterIsInstance<DefaultMutableTreeNode>()
            .firstOrNull { (it.userObject as? Item)?.subject is DevelopmentProfile } ?: return
        selectionPath = TreePath(node.path)
        scrollPathToVisible(selectionPath)
    }

    fun displayResources(member: Member, resources: List<Resource>) {
        val parent = lastSelectedPathComponent as? DefaultMutableTreeNode ?: return
        if (selected?.subject != member) return
        parent.removeAllChildren()
        parent.addSources(member)
        val group = parent.section("Resources", resources.size)
        for (resource in resources) {
            group.add(
                DefaultMutableTreeNode(
                    Item(
                        resource.name, resource.relative, AllIcons.FileTypes.Any_type,
                        file = resource.file
                    )
                )
            )
        }
        (model as DefaultTreeModel).nodeStructureChanged(parent)
        expandPath(TreePath(parent.path))
        if (resources.isNotEmpty()) expandPath(TreePath(group.path))
    }

    private fun member(member: Member): DefaultMutableTreeNode {
        val kind = if (member.entry != null) "Application" else "Library"
        val manifest = member.directory.resolve("package.hap")
        return DefaultMutableTreeNode(Item(member.name, kind, HapantaIcons.manifest, member, manifest))
            .apply { addSources(member) }
    }

    private fun DefaultMutableTreeNode.addSources(member: Member) {
        fun source(name: String, role: String) {
            val file = member.directory.resolve(name.removeSuffix(".Main") + ".hap")
            add(DefaultMutableTreeNode(Item(name, role, HapantaIcons.file, file = file)))
        }
        member.entry?.let { source(it, "Entry") }
        member.tests?.let { source(it, "Tests") }
        member.exposes.forEach { source(it, "Exposed") }
        val profile = member.development ?: return
        if (profile.operations.isNotEmpty()) {
            val item = Item("Local development", "", AllIcons.General.Settings, profile, profile.manifest)
            add(DefaultMutableTreeNode(item))
        }
    }

    private fun DefaultMutableTreeNode.section(name: String, count: Int): DefaultMutableTreeNode {
        val node = DefaultMutableTreeNode(Item(name, count.toString(), AllIcons.Nodes.Folder))
        if (count > 0) add(node)
        return node
    }

    private class Renderer : ColoredTreeCellRenderer() {
        override fun customizeCellRenderer(
            tree: JTree, value: Any?, selected: Boolean, expanded: Boolean, leaf: Boolean, row: Int, hasFocus: Boolean,
        ) {
            val item = (value as? DefaultMutableTreeNode)?.userObject as? Item ?: return
            icon = item.icon
            append(item.title)
            append("  " + item.subtitle, SimpleTextAttributes.GRAYED_ATTRIBUTES)
        }
    }
}
