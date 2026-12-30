package org.hapanta.idea.editor

import com.intellij.codeInsight.template.TemplateActionContext
import com.intellij.codeInsight.template.TemplateContextType
import com.intellij.codeStyle.AbstractConvertLineSeparatorsAction
import com.intellij.ide.actions.CreateFileFromTemplateAction
import com.intellij.ide.actions.CreateFileFromTemplateDialog
import com.intellij.ide.fileTemplates.FileTemplate
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiDirectory
import com.intellij.psi.PsiFile
import org.hapanta.idea.language.HapantaFileType
import org.hapanta.idea.language.HapantaIcons
import org.hapanta.idea.language.Tokens

internal class HapantaTemplateContext : TemplateContextType("Hapanta") {
    override fun isInContext(context: TemplateActionContext): Boolean {
        val file = context.file
        if (file.fileType !== HapantaFileType || file.name == "workspace.lock") return false
        val token = file.findElementAt(context.startOffset)?.node?.elementType
        return token !== Tokens.comment && token !== Tokens.string
    }
}

internal class NewSourceFile : CreateFileFromTemplateAction(), DumbAware {
    override fun buildDialog(project: Project, directory: PsiDirectory, builder: CreateFileFromTemplateDialog.Builder) {
        builder.setTitle("New Hapanta File")
            .addKind("Source file", HapantaIcons.file, "Hapanta File")
            .addKind("Standalone program", HapantaIcons.file, "Hapanta Program")
            .addKind("Test module", HapantaIcons.file, "Hapanta Tests")
    }

    override fun getActionName(directory: PsiDirectory, newName: String, templateName: String) =
        "Create Hapanta file $newName"

    public override fun createFileFromTemplate(
        name: String,
        template: FileTemplate,
        directory: PsiDirectory,
    ): PsiFile? {
        val source = super.createFileFromTemplate(name, template, directory) ?: return null
        // A newly created source should not immediately trigger H003 on Windows.
        val file = source.virtualFile
        if (file.detectedLineSeparator != "\n") {
            AbstractConvertLineSeparatorsAction.changeLineSeparators(directory.project, file, "\n")
        }
        return source
    }
}
