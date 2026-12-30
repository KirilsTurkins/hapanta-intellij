package org.hapanta.idea.execution

import com.intellij.openapi.fileChooser.FileChooserDescriptor
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.DocumentAdapter
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBTextField
import javax.swing.DefaultComboBoxModel
import javax.swing.JTextField
import javax.swing.event.DocumentEvent
import kotlin.reflect.KMutableProperty1

/** SettingsEditor can reset from and apply to different configurations. Bind each field once. */
internal class RunFields {
    private val loads = mutableListOf<(HapantaRunOptions) -> Unit>()
    private val saves = mutableListOf<(HapantaRunOptions) -> Unit>()

    fun reset(options: HapantaRunOptions) = loads.forEach { it(options) }
    fun applyTo(options: HapantaRunOptions) = saves.forEach { it(options) }

    fun text(property: KMutableProperty1<HapantaRunOptions, String?>) = JBTextField().apply {
        loads.add { text = property.get(it).orEmpty() }
        saves.add { property.set(it, text.trim()) }
    }

    fun suggestions(property: KMutableProperty1<HapantaRunOptions, String?>) = SuggestedName().apply {
        loads.add { selectedItem = property.get(it).orEmpty() }
        saves.add { property.set(it, editor.item?.toString().orEmpty().trim()) }
    }

    fun path(
        property: KMutableProperty1<HapantaRunOptions, String?>,
        title: String,
        descriptor: FileChooserDescriptor,
    ) = TextFieldWithBrowseButton().apply {
        addBrowseFolderListener(null, descriptor.withTitle(title))
        loads.add { text = property.get(it).orEmpty() }
        saves.add { property.set(it, text.trim()) }
    }

    fun flag(property: KMutableProperty1<HapantaRunOptions, Boolean>, label: String) = JBCheckBox(label).apply {
        loads.add { isSelected = property.get(it) }
        saves.add { property.set(it, isSelected) }
    }

    fun <T : Enum<T>> choice(
        property: KMutableProperty1<HapantaRunOptions, T>,
        items: Array<T>,
    ) = ComboBox(items).apply {
        loads.add {
            // Preserve a configuration imported from another OS even if its option is unavailable here.
            val value = property.get(it)
            if ((0 until itemCount).none { index -> getItemAt(index) == value }) addItem(value)
            selectedItem = value
        }
        saves.add { property.set(it, getItemAt(selectedIndex)) }
    }
}

/** Replacing suggestions must preserve custom input and must not count as a user edit. */
internal class SuggestedName : ComboBox<String>() {
    private var updating = false

    init {
        // Assigning isEditable here writes JComboBox's protected field and bypasses its UI delegate.
        setEditable(true)
    }

    fun suggest(choices: List<String>) {
        val current = editor.item
        val items = (listOf("") + choices).distinct()
        updating = true
        try {
            model = DefaultComboBoxModel(items.toTypedArray()).apply { selectedItem = current }
        } finally {
            updating = false
        }
    }

    fun onEdit(action: () -> Unit) {
        val field = editor.editorComponent as JTextField
        field.document.addDocumentListener(object : DocumentAdapter() {
            override fun textChanged(event: DocumentEvent) {
                if (!updating) action()
            }
        })
    }
}
