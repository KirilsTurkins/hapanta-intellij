package org.hapanta.idea.smoke

import com.intellij.openapi.application.EDT
import com.intellij.xdebugger.frame.XFullValueEvaluator
import com.intellij.xdebugger.frame.XValue
import com.intellij.xdebugger.frame.XValueNode
import com.intellij.xdebugger.frame.XValuePlace
import com.intellij.xdebugger.frame.presentation.XValuePresentation
import com.intellij.xdebugger.impl.ui.tree.nodes.XValuePresentationUtil
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import javax.swing.Icon

internal class DebugValue : XValueNode {
    private val rendered = CompletableDeferred<String>()

    override fun isObsolete() = rendered.isCompleted
    override fun setFullValueEvaluator(fullValueEvaluator: XFullValueEvaluator) = Unit

    override fun setPresentation(icon: Icon?, type: String?, value: String, hasChildren: Boolean) {
        rendered.complete(value)
    }

    override fun setPresentation(icon: Icon?, presentation: XValuePresentation, hasChildren: Boolean) {
        rendered.complete(XValuePresentationUtil.computeValueText(presentation))
    }

    companion object {
        suspend fun read(value: XValue): String {
            val node = DebugValue()
            withContext(Dispatchers.EDT) { value.computePresentation(node, XValuePlace.TREE) }
            return withTimeout(5_000) { node.rendered.await() }
        }
    }
}
