package org.hapanta.idea.manifest

/** Suggest one unambiguous spelling in a closed set of field names or values. */
internal data class ManifestCorrection(val offset: Int, val original: String, val replacement: String) {
    companion object {
        fun find(manifest: Manifest, offset: Int): ManifestCorrection? {
            val record = manifest.recordAt(offset) ?: return null
            val entry = record.entryAt(offset) ?: return null
            if (ManifestSchema.field(record.section, entry.key) == null) {
                val keys = record.remaining(offset).map { it.name }
                return suggest(entry.start, entry.key, keys)
            }

            val literal = entry.literalAt(offset)?.takeIf { it.closed } ?: return null
            // Consumer aliases, paths, permission names and free text are intentionally left alone.
            val supported = when (record.section) {
                "profiles" -> entry.key == "cpu" || entry.key == "base"
                "tasks" -> entry.key == "action" || entry.key == "profile" || entry.key == "depends"
                else -> false
            }
            if (!supported) return null
            val choices = manifest.choices(record, entry)
            if (literal.text in choices) return null
            val remaining = choices.filter { option ->
                option.none { it.isISOControl() || it == '"' || it == '\\' } && entry.values.none { it.text == option }
            }
            return suggest(literal.start + 1, literal.text, remaining)
        }

        private fun suggest(offset: Int, word: String, choices: List<String>): ManifestCorrection? {
            if (word.length !in 2..65 || word in choices) return null
            val exactCase = choices.singleOrNull { it.equals(word, ignoreCase = true) }
            val candidate = exactCase ?: choices.singleOrNull { oneEdit(word, it) } ?: return null
            return ManifestCorrection(offset, word, candidate)
        }

        private fun oneEdit(word: String, expected: String): Boolean {
            if (kotlin.math.abs(word.length - expected.length) > 1) return false
            val at = word.commonPrefixWith(expected).length
            return when {
                word.length < expected.length -> word == expected.removeRange(at, at + 1)
                word.length > expected.length -> word.removeRange(at, at + 1) == expected
                at == word.length -> false
                word.substring(at + 1) == expected.substring(at + 1) -> true
                else -> at + 1 < word.length && word[at] == expected[at + 1] && word[at + 1] == expected[at] &&
                        word.substring(at + 2) == expected.substring(at + 2)
            }
        }
    }
}
