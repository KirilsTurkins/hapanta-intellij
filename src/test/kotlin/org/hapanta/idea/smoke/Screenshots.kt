package org.hapanta.idea.smoke

import com.intellij.ui.components.ActionLink
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import java.awt.Container
import java.awt.image.BufferedImage
import java.nio.file.Path
import javax.imageio.ImageIO
import javax.swing.JComponent

internal fun JComponent.link(title: String) = UIUtil.findComponentsOfType(this, ActionLink::class.java)
    .single { it.text == title }

internal suspend fun until(condition: () -> Boolean) = withTimeout(30_000) {
    while (!condition()) delay(100)
}

internal inline fun <reified T : JComponent> JComponent.child() =
    checkNotNull(UIUtil.findComponentOfType(this, T::class.java)) { "No ${T::class.java.simpleName} in this view" }

internal class Screenshots(private val output: Path) {
    operator fun invoke(component: JComponent, name: String, width: Int, height: Int? = null) {
        val original = component.size
        component.setSize(JBUI.scale(width), height?.let(JBUI::scale) ?: component.preferredSize.height)
        layout(component)
        val image = BufferedImage(component.width, component.height, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        try {
            graphics.color = component.background ?: UIUtil.getPanelBackground()
            graphics.fillRect(0, 0, image.width, image.height)
            component.printAll(graphics)
        } finally {
            graphics.dispose()
            component.size = original
            component.revalidate()
        }
        ImageIO.write(image, "png", output.resolve("$name.png").toFile())
    }

    private fun layout(container: Container) {
        container.doLayout()
        container.components.filterIsInstance<Container>().forEach(::layout)
    }
}
