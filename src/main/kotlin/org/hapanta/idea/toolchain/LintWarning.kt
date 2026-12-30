package org.hapanta.idea.toolchain

import java.nio.file.Path

/** Compiler errors are deliberately absent. Hapanta accepts only warnings in --disable. */
internal enum class LintWarning(val title: String) {
    H101("Unused local binding or parameter"),
    H102("Unreferenced private declaration"),
    H103("Binding hides an outer declaration"),
    H104("Public declaration without documentation"),
    H105("Repeated test title"),
    H106("Empty test title"),
    H201("Trailing spaces or tabs"),
    H202("Tab in indentation"),
    H203("Missing final line feed"),
    H204("Redundant blank line"),
    H205("Invisible bidirectional control character"),
    ;

    companion object {
        fun arguments(path: Path, disabled: Set<LintWarning>, json: Boolean): List<String> = buildList {
            add("lint")
            add(if (json) "--jsonl" else "--compact")
            if (disabled.isNotEmpty()) {
                add("--disable=" + entries.filter(disabled::contains).joinToString(",") { it.name })
            }
            add(path.toString())
        }
    }
}
