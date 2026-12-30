package org.hapanta.idea.smoke

import com.intellij.codeInsight.lookup.Lookup
import com.intellij.openapi.application.EDT
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.TextEditor
import com.intellij.openapi.project.Project
import com.intellij.openapi.roots.ProjectFileIndex
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.platform.lsp.api.LspClient
import com.intellij.platform.lsp.api.LspClientManager
import com.intellij.platform.lsp.api.LspServerState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.eclipse.lsp4j.CallHierarchyIncomingCallsParams
import org.eclipse.lsp4j.CallHierarchyOutgoingCallsParams
import org.eclipse.lsp4j.CallHierarchyPrepareParams
import org.eclipse.lsp4j.CompletionParams
import org.eclipse.lsp4j.DefinitionParams
import org.eclipse.lsp4j.DocumentHighlightParams
import org.eclipse.lsp4j.DocumentSymbolParams
import org.eclipse.lsp4j.FoldingRangeRequestParams
import org.eclipse.lsp4j.HoverParams
import org.eclipse.lsp4j.Position
import org.eclipse.lsp4j.ReferenceContext
import org.eclipse.lsp4j.ReferenceParams
import org.eclipse.lsp4j.SemanticTokensParams
import org.hapanta.idea.lsp.HapantaLsp
import java.nio.file.Files

/** Make requests over the production IDEA client. The starter never speaks directly to the server. */
internal class LanguageServerChecks(private val project: Project) {
    private val manager = LspClientManager.getInstance(project)

    suspend fun run(source: VirtualFile) {
        open(source)
        val client = withTimeout(30_000) {
            fun running() = manager.getClients(HapantaLsp::class.java).find { it.state == LspServerState.Running }
            while (running() == null) delay(100)
            checkNotNull(running())
        }
        checkNames(client, source)
        checkHierarchy(client, source)
        checkDesktop(client, source)
    }

    private suspend fun open(file: VirtualFile) = withContext(Dispatchers.EDT) {
        FileEditorManager.getInstance(project).openAndSelect<TextEditor>(file)
        check(ProjectFileIndex.getInstance(project).isInContent(file)) { "No content root for $file" }
    }

    private suspend fun checkNames(client: LspClient, file: VirtualFile) {
        val id = client.getDocumentIdentifier(file)
        val hover = client.awaitHover(HoverParams(id, Position(0, 11)))
        check("multiply" in hover) { hover }
        val symbols = client.sendRequest { it.textDocumentService.documentSymbol(DocumentSymbolParams(id)) }
        check(symbols.toString().contains("answer")) { symbols.toString() }
        val tokens = client.sendRequest { it.textDocumentService.semanticTokensFull(SemanticTokensParams(id)) }
        check(!tokens?.data.isNullOrEmpty())
        val refs = ReferenceParams(id, Position(0, 2), ReferenceContext(true))
        val uses = client.sendRequest { it.textDocumentService.references(refs) }
        check(uses?.map { it.range.start.line } == listOf(0, 1)) { uses.toString() }
        val highlights =
            client.sendRequest { it.textDocumentService.documentHighlight(DocumentHighlightParams(id, Position(0, 2))) }
        check(highlights?.map { it.range.start.line } == listOf(0, 1)) { highlights.toString() }
        println("Live LSP startup, hover, document symbols, semantic tokens, highlights and references passed")
    }

    private suspend fun checkHierarchy(client: LspClient, source: VirtualFile) {
        val file = checkNotNull(source.parent.findChild("debug.hap"))
        open(file)
        val id = client.getDocumentIdentifier(file)
        client.awaitHover(HoverParams(id, Position(0, 1)))
        val params = CallHierarchyPrepareParams(id, Position(0, 1))
        val root = client.sendRequest { it.textDocumentService.prepareCallHierarchy(params) }?.single()
        check(root?.name == "Double") { root.toString() }
        val callers = client.sendRequest {
            it.textDocumentService.callHierarchyIncomingCalls(CallHierarchyIncomingCallsParams(root))
        }
        val main = checkNotNull(callers?.single()?.from)
        check(main.name == "Main")
        val callees = client.sendRequest {
            it.textDocumentService.callHierarchyOutgoingCalls(CallHierarchyOutgoingCallsParams(main))
        }
        check(callees.orEmpty().any { it.to.name == "Double" })
        val folds = client.sendRequest { it.textDocumentService.foldingRange(FoldingRangeRequestParams(id)) }
        check(folds.orEmpty().any { it.startLine == 0 && it.endLine == 2 }) { folds.toString() }
        println("Call hierarchy in both directions and equation folding passed")
    }

    private suspend fun checkDesktop(client: LspClient, source: VirtualFile) {
        val directory = source.toNioPath().parent
        val path = directory.resolve("studio/main.hap")
        val main = checkNotNull(LocalFileSystem.getInstance().refreshAndFindFileByNioFile(path))
        open(main)
        val lines = Files.readAllLines(path)
        val line = lines.indexOfFirst { "std.ui.Run" in it }
        fun point(text: String) = Position(line, lines[line].indexOf(text) + 1)
        val id = client.getDocumentIdentifier(main)
        val module = client.awaitHover(HoverParams(id, point("ui.Run")))
        check("Build interface descriptions" in module) { module }
        val verb = client.awaitHover(HoverParams(id, point("Run")))
        check("⎕ window Run spec" in verb && "window grant" in verb && "Build interface" !in verb) { verb }

        val completion = client.sendRequest { it.textDocumentService.completion(CompletionParams(id, point("Run"))) }
        val items = completion?.right?.items ?: completion?.left
        val edit = items.orEmpty().single { it.label == "std.ui.Run" }.textEdit.left
        check(edit.newText == "std.ui.Run" && edit.range.start.character == lines[line].indexOf("std.ui.Run")) { edit }
        val definitions =
            client.sendRequest { it.textDocumentService.definition(DefinitionParams(id, point("window"))) }
        check(definitions?.left?.single()?.uri?.endsWith("workspace.hap") == true) { definitions.toString() }
        checkEditorCompletion()
        println("Desktop starter, module and member hover, qualified completion and grant navigation passed")
    }

    private suspend fun checkEditorCompletion() = withContext(Dispatchers.EDT) {
        val editor = checkNotNull(FileEditorManager.getInstance(project).selectedTextEditor)
        val before = editor.document.text
        val start = before.indexOf("std.ui.Run")
        editor.caretModel.moveToOffset(start + "std.ui.R".length)
        val lookup = editor.completion("Run")
        lookup.currentItem = lookup.items.first { it.lookupString.endsWith("Run") }
        lookup.finishLookup(Lookup.REPLACE_SELECT_CHAR)
        check(editor.document.text == before) {
            "Qualified completion produced: " + editor.document.text.substring(start).take(60)
        }
    }

    // A project-wide server may be running before IDEA delivers this file's didOpen.
    private suspend fun LspClient.awaitHover(params: HoverParams) = withTimeout(20_000) {
        var result = sendRequest { it.textDocumentService.hover(params) }
        while (result == null) {
            delay(100)
            result = sendRequest { it.textDocumentService.hover(params) }
        }
        result.contents.toString()
    }
}
