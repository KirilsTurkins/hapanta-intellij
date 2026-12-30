package org.hapanta.idea.lsp

import com.intellij.openapi.components.Service
import com.intellij.openapi.project.Project
import com.intellij.platform.lsp.api.LspClientManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.hapanta.idea.settings.HapantaSettings

/** Draining pending requests may wait for a read action. Never stop an LSP client on the EDT. */
@Service(Service.Level.PROJECT)
internal class ServerLifecycle(private val project: Project, private val scope: CoroutineScope) {
    private val transition = Mutex()

    fun restart() = scope.launch(Dispatchers.IO) {
        transition.withLock {
            if (project.isDisposed) return@withLock
            val clients = LspClientManager.getInstance(project)
            if (HapantaSettings.get(project).languageServer) {
                clients.stopAndRestartClientsIfNeeded(HapantaLsp::class.java)
            } else {
                clients.stopClients(HapantaLsp::class.java)
            }
        }
    }
}
