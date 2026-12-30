package org.hapanta.idea.ui

import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project

/** A selection change supersedes the pending request, even if the worker has already finished. */
internal class LatestQuery(private val project: Project) {
    @Volatile
    private var current: Request<*>? = null

    fun cancel() {
        val previous = current
        current = null
        previous?.indicator?.cancel()
    }

    fun <T : Any> submit(
        title: String,
        load: () -> T,
        display: (T) -> Unit,
        failed: (String) -> Unit,
        cancelled: () -> Unit,
    ) {
        cancel()
        if (project.isDisposed) return
        val request = Request(title, load, display, failed, cancelled)
        current = request
        request.queue()
    }

    private inner class Request<T : Any>(
        title: String,
        private val load: () -> T,
        private val display: (T) -> Unit,
        private val failed: (String) -> Unit,
        private val cancelled: () -> Unit,
    ) : Task.Backgroundable(project, title, true) {
        @Volatile
        var indicator: ProgressIndicator? = null
        private var result: T? = null
        private fun active() = current === this && !project.isDisposed

        override fun run(indicator: ProgressIndicator) {
            this.indicator = indicator
            try {
                if (active()) result = load()
            } finally {
                this.indicator = null
            }
        }

        override fun onSuccess() {
            if (active()) result?.let(display)
        }

        override fun onCancel() {
            if (active()) cancelled()
        }

        override fun onThrowable(error: Throwable) {
            if (active()) failed(error.message ?: "Hapanta could not complete the request.")
        }

        override fun onFinished() {
            if (current === this) current = null
        }
    }
}
