package org.hapanta.idea.settings

import com.intellij.ide.util.PropertiesComponent
import com.intellij.openapi.project.Project
import org.hapanta.idea.toolchain.LintWarning

/** Keep local executable paths and editor preferences out of shared project files. */
internal data class HapantaSettings(
    val compiler: String = "",
    val glyphLeader: Boolean = true,
    val languageServer: Boolean = true,
    val lint: Boolean = true,
    val typeHints: Boolean = true,
    val disabledWarnings: Set<LintWarning> = emptySet(),
) {
    fun save(project: Project) {
        with(PropertiesComponent.getInstance(project)) {
            setValue(COMPILER, compiler, "")
            setValue(LEADER, glyphLeader, true)
            setValue(LANGUAGE_SERVER, languageServer, true)
            setValue(LINT, lint, true)
            setValue(HINTS, typeHints, true)
            setValue(DISABLED, disabledWarnings.joinToString(",") { it.name }, "")
        }
    }

    companion object {
        private const val PREFIX = "org.hapanta.language."
        private const val COMPILER = PREFIX + "executablePath"
        private const val LEADER = PREFIX + "glyphLeader"
        private const val LANGUAGE_SERVER = PREFIX + "languageServer"
        private const val LINT = PREFIX + "lint"
        private const val HINTS = PREFIX + "typeHints"
        private const val DISABLED = PREFIX + "disabledWarnings"

        fun get(project: Project): HapantaSettings = with(PropertiesComponent.getInstance(project)) {
            val disabled = getValue(DISABLED, "").split(',')
            HapantaSettings(
                getValue(COMPILER, ""),
                getBoolean(LEADER, true),
                getBoolean(LANGUAGE_SERVER, true),
                getBoolean(LINT, true),
                getBoolean(HINTS, true),
                LintWarning.entries.filterTo(linkedSetOf()) { it.name in disabled },
            )
        }
    }
}
