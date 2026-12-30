package org.hapanta.idea.lsp

import com.intellij.execution.ExecutionException
import com.intellij.openapi.components.service
import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.platform.lsp.api.LspIntegrationProvider
import com.intellij.platform.lsp.api.ProjectWideLspClientDescriptor
import com.intellij.platform.lsp.api.customization.LspCustomization
import com.intellij.platform.lsp.api.customization.LspSemanticTokensSupport
import org.hapanta.idea.editor.HapantaColors
import org.hapanta.idea.language.LanguageFacts
import org.hapanta.idea.language.isHapantaSource
import org.hapanta.idea.settings.HapantaSettings
import org.hapanta.idea.toolchain.CompanionTool
import org.hapanta.idea.toolchain.HapantaToolchain
import java.nio.file.Path

internal class HapantaLsp : LspIntegrationProvider {
    override fun fileOpened(
        project: Project,
        file: VirtualFile,
        clientStarter: LspIntegrationProvider.LspClientStarter,
    ) {
        if (!file.isHapantaSource() || !HapantaSettings.get(project).languageServer) return
        val installation = try {
            HapantaToolchain.resolve(project)
        } catch (_: ExecutionException) {
            // The editor notification provides the path to Settings without a repeating startup error.
            return
        }
        if (installation.has(CompanionTool.LSP)) clientStarter.ensureClientStarted(Descriptor(project, file))
    }

    private class Descriptor(
        project: Project,
        document: VirtualFile,
    ) : ProjectWideLspClientDescriptor(project, "Hapanta") {
        private val cwd = project.basePath?.let(Path::of) ?: document.toNioPath().parent

        override fun isSupportedFile(file: VirtualFile) = file.isHapantaSource()
        override fun getLanguageId(file: VirtualFile) = "hapanta"
        override fun createCommandLine() = HapantaToolchain.command(project, cwd, listOf("lsp"))
        override val lspCustomization = Features
    }

    private object Features : LspCustomization() {
        override val semanticTokensCustomizer = object : LspSemanticTokensSupport() {
            override val tokenTypes = LanguageFacts.semanticTypes
            override val tokenModifiers = LanguageFacts.semanticModifiers
            override fun getTextAttributesKey(tokenType: String, modifiers: List<String>): TextAttributesKey? =
                HapantaColors.semantic(tokenType, modifiers)
        }
    }

    companion object {
        fun restart(project: Project) = project.service<ServerLifecycle>().restart()
    }
}
