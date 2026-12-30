package org.hapanta.idea.testing

/** stdout and stderr are independent byte streams and can reach IDEA in either order. */
internal class AssertionOutput(private val report: (Result) -> Unit) {
    data class Result(val title: String, val failure: String? = null)

    private val out = StringBuilder()
    private val err = StringBuilder()
    private var failedTitle: String? = null
    private var lastError = ""
    private var failureReported = false

    @Synchronized
    fun append(text: String, error: Boolean) {
        val buffer = if (error) err else out
        buffer.append(text)
        var start = 0
        while (true) {
            val end = buffer.indexOf("\n", start)
            if (end < 0) break
            line(buffer.substring(start, end).removeSuffix("\r"), error)
            start = end + 1
        }
        buffer.delete(0, start)
    }

    private fun line(text: String, error: Boolean) {
        if (error) {
            when {
                text.startsWith("FAIL  ") -> failedTitle = text.drop(6).ifBlank { "Untitled assertion" }
                failedTitle != null -> fail(failedTitle!!, text)
                text.isNotBlank() -> lastError = text
            }
        } else if (text.startsWith("PASS  ")) {
            report(Result(text.drop(6).ifBlank { "Untitled assertion" }))
        }
    }

    @Synchronized
    fun finish(exitCode: Int) {
        if (out.isNotEmpty()) line(out.toString(), false)
        if (err.isNotEmpty()) line(err.toString(), true)
        val pending = failedTitle
        if (pending != null) fail(pending, "Assertion failed")
        if (exitCode != 0 && !failureReported) {
            fail("Hapanta test process", lastError.ifBlank { "Process exited with code $exitCode." })
        }
    }

    private fun fail(title: String, message: String) {
        report(Result(title, message))
        failedTitle = null
        failureReported = true
    }
}
