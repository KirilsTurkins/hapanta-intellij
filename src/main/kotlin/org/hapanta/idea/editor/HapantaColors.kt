package org.hapanta.idea.editor

import com.intellij.openapi.editor.colors.TextAttributesKey
import com.intellij.openapi.options.colors.AttributesDescriptor
import com.intellij.openapi.options.colors.ColorDescriptor
import com.intellij.openapi.options.colors.ColorSettingsPage
import org.hapanta.idea.language.HapantaIcons
import com.intellij.openapi.editor.DefaultLanguageHighlighterColors as Defaults

internal object HapantaColors {
    private val descriptors = mutableListOf<AttributesDescriptor>()

    private fun color(id: String, description: String, fallback: TextAttributesKey): TextAttributesKey =
        TextAttributesKey.createTextAttributesKey("HAPANTA_$id", fallback).also {
            descriptors.add(AttributesDescriptor(description, it))
        }

    val form = color("BUILTIN_FORM", "Form", Defaults.KEYWORD)
    val field = color("FIELD_LABEL", "Field or axis label", Defaults.INSTANCE_FIELD)
    val control = color("CONTROL", "Assignment, request or law", Defaults.KEYWORD)
    val operator = color("OPERATOR", "Primitive or operator", Defaults.OPERATION_SIGN)
    val parameter = color("PARAMETER", "Parameter", Defaults.PARAMETER)
    val value = color("VALUE", "Local value", Defaults.LOCAL_VARIABLE)
    val module = color("MODULE", "Module", Defaults.CLASS_REFERENCE)
    val declaration = color("DECLARATION", "Verb declaration", Defaults.FUNCTION_DECLARATION)
    val call = color("CALL", "Verb reference", Defaults.FUNCTION_CALL)
    val standard = color("STANDARD", "Standard library verb", Defaults.STATIC_METHOD)
    val nesting = listOf(Defaults.FUNCTION_DECLARATION, Defaults.NUMBER, Defaults.INSTANCE_FIELD)
        .mapIndexed { index, fallback ->
            color("BRACKET_LEVEL_${index + 1}", "Bracket nesting level ${index + 1}", fallback)
        }

    fun attributes() = descriptors.toTypedArray()

    fun semantic(type: String, modifiers: List<String>): TextAttributesKey? = when (type) {
        "variable" -> value
        "function" -> when {
            "declaration" in modifiers -> declaration
            "defaultLibrary" in modifiers -> standard
            else -> call
        }

        "keyword" -> Defaults.CONSTANT
        "comment" -> Defaults.LINE_COMMENT
        "string" -> Defaults.STRING
        "number" -> Defaults.NUMBER
        "parameter" -> parameter
        "type" -> form
        "namespace" -> module
        "property" -> field
        // The server groups all punctuation together. Preserve finer lexical and nesting colors.
        "operator" -> null
        else -> null
    }
}

internal class HapantaColorSettings : ColorSettingsPage {
    override fun getDisplayName() = "Hapanta"
    override fun getIcon() = HapantaIcons.file
    override fun getHighlighter() = HapantaHighlighter().getSyntaxHighlighter(null, null)
    override fun getColorDescriptors() = ColorDescriptor.EMPTY_ARRAY
    override fun getAttributeDescriptors() = HapantaColors.attributes()
    override fun getAdditionalHighlightingTagToDescriptorMap() = mapOf(
        "second" to HapantaColors.nesting[1], "third" to HapantaColors.nesting[2],
        "decl" to HapantaColors.declaration, "arg" to HapantaColors.parameter,
        "module" to HapantaColors.module, "std" to HapantaColors.standard,
    )

    override fun getDemoText() = """
        ⍝ Total each row by folding the day axis.
        <decl>Totals</decl> <arg>table</arg>∷ℤ[row,day] ⇐ +/@day <arg>table</arg>

        week ← ⟨values: <second>[</second>4‿7 ⋄ 3‿1<second>]</second>@<second>[row,day]</second>,
                info: <second>⟨</second>active: true, days: <third>["Mon" ⋄ "Tue"]</third><second>⟩</second>⟩
        ⎕ <module>std.io.console</module>.<std>Print</std> Totals week.values
    """.trimIndent()
}
