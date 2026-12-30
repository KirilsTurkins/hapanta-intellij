package org.hapanta.idea.execution

import com.intellij.execution.actions.ConfigurationContext
import com.intellij.execution.actions.LazyRunConfigurationProducer
import com.intellij.execution.lineMarker.RunLineMarkerContributor
import com.intellij.icons.AllIcons
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.util.Ref
import com.intellij.psi.PsiElement
import com.intellij.psi.util.CachedValueProvider
import com.intellij.psi.util.CachedValuesManager
import org.hapanta.idea.language.HapantaToken
import org.hapanta.idea.language.HeadingKind
import org.hapanta.idea.language.ModuleHeadings
import org.hapanta.idea.language.TokenKind
import org.hapanta.idea.language.Tokens
import org.hapanta.idea.language.isHapantaSource
import org.hapanta.idea.language.isProgramSource
import java.nio.file.Path

internal class HapantaRunProducer : LazyRunConfigurationProducer<HapantaRunConfiguration>() {
    override fun getConfigurationFactory() = HapantaConfigurationType.factory

    override fun setupConfigurationFromContext(
        config: HapantaRunConfiguration,
        context: ConfigurationContext,
        sourceElement: Ref<PsiElement>,
    ): Boolean {
        val (command, target) = selected(context) ?: return false
        config.settings.command = command
        config.settings.source = target.toString()
        config.name = "${command.label} ${target.fileName}"
        return true
    }

    override fun isConfigurationFromContext(config: HapantaRunConfiguration, context: ConfigurationContext): Boolean {
        val (command, target) = selected(context) ?: return false
        return config.matches(command, target)
    }

    private fun selected(context: ConfigurationContext): Pair<HapantaCommand, Path>? {
        val element = context.psiLocation ?: return null
        val file = element.containingFile?.virtualFile?.takeIf { it.isHapantaSource() } ?: return null
        val test = element.isTestTitle()
        val command = when {
            file.name == SourceTargets.WORKSPACE -> HapantaCommand.VERIFY
            test || file.name == "tests.hap" -> HapantaCommand.TEST
            else -> HapantaCommand.RUN
        }
        val target = if (test) file.toNioPath() else file.contextTarget(context.project, command)
        return command to (target ?: return null)
    }
}

internal class HapantaRunMarkers : RunLineMarkerContributor(), DumbAware {
    override fun getInfo(element: PsiElement): Info? {
        val kind = (element.node.elementType as? HapantaToken)?.kind ?: return null
        if (kind != TokenKind.STRING && (kind != TokenKind.VERB || !element.textMatches("Main"))) return null
        if (!element.containingFile.virtualFile.isProgramSource()) return null
        return when (element.heading()) {
            HeadingKind.TEST -> withExecutorActions(AllIcons.RunConfigurations.TestState.Run)
            HeadingKind.VERB -> withExecutorActions(AllIcons.Actions.Execute)
            else -> null
        }
    }
}

private fun PsiElement.isTestTitle() = node.elementType === Tokens.string && heading() == HeadingKind.TEST

/** Reuse the index scanner in dumb mode and while edits have yet to reach the disk index. */
private fun PsiElement.heading(): HeadingKind? {
    val file = containingFile
    val headings = CachedValuesManager.getCachedValue(file) {
        val result = mutableMapOf<Int, HeadingKind>()
        ModuleHeadings.scan(file.viewProvider.contents) { result[it.offset] = it.kind }
        CachedValueProvider.Result.create(result, file)
    }
    return headings[textOffset]
}
