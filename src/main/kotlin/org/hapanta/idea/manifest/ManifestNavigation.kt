package org.hapanta.idea.manifest

import com.intellij.codeInsight.navigation.actions.GotoDeclarationHandler
import com.intellij.model.Pointer
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.util.text.StringUtil.escapeXmlEntities
import com.intellij.platform.backend.documentation.DocumentationResult
import com.intellij.platform.backend.documentation.DocumentationTarget
import com.intellij.platform.backend.documentation.DocumentationTargetProvider
import com.intellij.platform.backend.presentation.TargetPresentation
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.PsiManager

internal class ManifestNavigation : GotoDeclarationHandler, DumbAware {
    override fun getGotoDeclarationTargets(source: PsiElement?, offset: Int, editor: Editor): Array<PsiElement>? {
        val file = source?.containingFile ?: return null
        val target = resolve(file, offset) ?: return null
        return arrayOf(target)
    }

    internal fun resolve(file: PsiFile, offset: Int): PsiElement? {
        val manifest = file.manifest() ?: return null
        val record = manifest.recordAt(offset) ?: return null
        val entry = record.entryAt(offset) ?: return null
        val value = entry.literalAt(offset)?.text ?: return null
        if (ManifestNames.namesPackages(record.section, entry.key)) {
            return ManifestNames.declaration(file, record.section, value)
        }
        if (record.section == "tasks" && entry.key in setOf("depends", "profile")) {
            val section = if (entry.key == "depends") "tasks" else "profiles"
            val declaration = manifest.values(section, "name").singleOrNull { it.text == value } ?: return null
            return file.findElementAt(declaration.start)
        }
        val parent = file.virtualFile?.parent ?: return null
        val path = ManifestFiles.relative(record.section, entry.key, value) ?: return null
        val target = ManifestFiles.find(parent, path) ?: return null
        return PsiManager.getInstance(file.project).findFile(target)
    }
}

internal class ManifestDocumentation : DocumentationTargetProvider {
    override fun documentationTargets(file: PsiFile, offset: Int): List<DocumentationTarget> {
        val record = file.manifest()?.recordAt(offset) ?: return emptyList()
        val entry = record.entryAt(offset) ?: return emptyList()
        if (offset >= entry.start + entry.key.length) return emptyList()
        val field = ManifestSchema.field(record.section, entry.key) ?: return emptyList()
        return listOf(Target(record.section, field))
    }

    private class Target(section: String, private val field: Field) : DocumentationTarget {
        private val title = "$section  ·  ${field.name}"
        override fun createPointer(): Pointer<Target> = Pointer.hardPointer(this)
        override fun computePresentation(): TargetPresentation = TargetPresentation.builder(title).presentation()
        override fun computeDocumentation() = DocumentationResult.documentation(buildString {
            append("<div class='definition'><pre>${escapeXmlEntities(title)}</pre></div>")
            append("<div class='content'><p>${escapeXmlEntities(field.help)}</p>")
            if (field.choices.isNotEmpty()) {
                append("<p><code>${escapeXmlEntities(field.choices.joinToString())}</code></p>")
            }
            append("</div>")
        })
    }
}
