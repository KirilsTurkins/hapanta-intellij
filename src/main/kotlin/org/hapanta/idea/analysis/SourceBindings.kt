package org.hapanta.idea.analysis

/** Stable locations within a compiler snapshot. Keys are opaque and can change when a column moves. */
internal data class Declaration(
    val span: Span,
    val key: String,
    val name: String,
    val role: String,
    val shared: Boolean,
)

internal data class Reference(val span: Span, val key: String, val declaration: Boolean)
internal data class SourceBindings(val declarations: List<Declaration>, val references: List<Reference>)
