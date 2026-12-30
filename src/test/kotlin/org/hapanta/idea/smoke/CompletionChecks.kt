package org.hapanta.idea.smoke

import com.intellij.codeInsight.completion.CodeCompletionHandlerBase
import com.intellij.codeInsight.completion.CompletionType
import com.intellij.codeInsight.lookup.LookupManager
import com.intellij.codeInsight.lookup.impl.LookupImpl
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.wm.IdeFocusManager
import com.intellij.openapi.wm.awaitFocusSettlesDown
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/** Tab selection precedes the asynchronous focus transfer. Invoke completion after that transfer settles. */
internal suspend fun Editor.completion(match: String): LookupImpl = withTimeout(25_000) {
    val project = checkNotNull(project)
    IdeFocusManager.getInstance(project).awaitFocusSettlesDown()
    val editor = this@completion
    check(FileEditorManager.getInstance(project).selectedTextEditor === editor)
    CodeCompletionHandlerBase.createHandler(CompletionType.BASIC).invokeCompletion(project, editor)
    val lookup = withTimeoutOrNull(20_000) {
        var current = LookupManager.getActiveLookup(editor)
        while (current?.items?.none { it.lookupString.endsWith(match) } != false) {
            delay(50)
            current = LookupManager.getActiveLookup(editor)
        }
        current as LookupImpl
    }
    checkNotNull(lookup) {
        val entries = LookupManager.getActiveLookup(editor)?.items?.take(20)?.map { it.lookupString }
        "Expected completion for $match at ${editor.caretModel.offset}, active lookup entries $entries"
    }
}
