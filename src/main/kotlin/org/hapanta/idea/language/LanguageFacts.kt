package org.hapanta.idea.language

/**
 * Hapanta 1's lexical contract. Name ranges are defined by the scanner, independent
 * of the JVM's Unicode version. Keep the two semantic lists in protocol order.
 */
internal object LanguageFacts {
    val forms = setOf(
        "ℤ", "ℚ", "flag", "text", "char", "unit",
        "i8", "i16", "i32", "i64", "u8", "u16", "u32", "u64", "f32", "f64",
    )
    val semanticTypes = listOf(
        "variable", "function", "keyword", "comment", "string", "number", "operator",
        "parameter", "type", "namespace", "property",
    )
    val semanticModifiers = listOf("declaration", "readonly", "defaultLibrary")

    val pairs = mapOf('(' to ')', '[' to ']', '{' to '}', '⟨' to '⟩', '⟦' to '⟧')
    const val OPERATORS = "+-×÷∣⌊⌈⋆√⍟∑!⊤⊥=≠<≤>≥≡≢∧∨⊻¬∵⍪⍴⍳⍸⊂⊃↑↓⌽⍉▽⍋⍒∊∪∩∖⍷⊆⍙⊐⊒⊔" +
            "/\\⌜⌺⌸¨⍤∘⊸⟜⍨⍥⍣⌾⊣⊢⍞⍕⍠⍰⊩→⇝…‿@"
    const val CONTROL = "←⇐⎕⊨↞↯∷▦"

    fun isNameStart(c: Int): Boolean = when (c) {
        '×'.code, '÷'.code -> false
        in 0x41..0x5a, in 0x61..0x7a, in 0xc0..0x2af, in 0x370..0x1fff,
        in 0x3040..0xd7af, in 0xf900..0xfaff, in 0x20000..0x3134f,
        '∆'.code, 'ℤ'.code, 'ℚ'.code -> true

        else -> false
    }

    fun isNamePart(c: Int) = c in 0x30..0x39 || isNameStart(c)

    fun isVerbStart(c: Int) = when (c) {
        '×'.code -> false
        in 0x41..0x5a, in 0xc0..0xde, in 0x391..0x3ab, in 0x410..0x42f, '∆'.code -> true
        else -> false
    }
}
