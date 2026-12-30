package org.hapanta.idea.analysis

import com.intellij.codeInsight.intention.IntentionAction
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.InputValidatorEx
import com.intellij.openapi.ui.Messages
import com.intellij.psi.PsiFile
import org.hapanta.idea.language.HeadingKind
import org.hapanta.idea.language.ModuleHeadings
import org.hapanta.idea.language.TextLiteral

/** Prompt for a meaningful title instead of manufacturing a numbered duplicate. */
internal class RenameTestTitle(private val span: Span, private val stamp: Long) : IntentionAction, DumbAware {
    override fun getText() = "Change test title…"
    override fun getFamilyName() = "Hapanta quick fixes"
    override fun startInWriteAction() = false

    override fun isAvailable(project: Project, editor: Editor?, file: PsiFile): Boolean {
        val document = file.viewProvider.document ?: return false
        if (!document.isWritable || stamp != document.modificationStamp || document.textLength < span.end) return false
        return TextLiteral.decode(document.charsSequence.subSequence(span.start, span.end).toString()) != null
    }

    override fun invoke(project: Project, editor: Editor?, file: PsiFile) {
        if (!isAvailable(project, editor, file)) return
        val document = file.viewProvider.document ?: return
        val body = document.immutableCharSequence
        val previous = TextLiteral.decode(body.subSequence(span.start, span.end).toString()) ?: return
        val others = mutableSetOf<String>()
        ModuleHeadings.scan(body) {
            if (it.kind == HeadingKind.TEST && it.offset != span.start) others.add(it.name)
        }
        val validator = object : InputValidatorEx {
            override fun getErrorText(inputString: String): String? = when {
                inputString.isBlank() -> "Describe the expected behavior."
                inputString in others -> "Another test already uses this title."
                else -> null
            }
        }
        val title = Messages.showInputDialog(
            project, "Test title:", "Change Hapanta Test Title", null, previous, validator,
        ) ?: return
        if (!isAvailable(project, editor, file)) return
        WriteCommandAction.runWriteCommandAction(project, "Change Hapanta Test Title", null, {
            document.replaceString(span.start, span.end, TextLiteral.encode(title))
        }, file)
    }
}
