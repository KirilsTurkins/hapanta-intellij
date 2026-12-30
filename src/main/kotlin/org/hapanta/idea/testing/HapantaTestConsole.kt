package org.hapanta.idea.testing

import com.intellij.execution.Executor
import com.intellij.execution.configurations.RunConfiguration
import com.intellij.execution.process.ProcessOutputTypes
import com.intellij.execution.testframework.TestConsoleProperties
import com.intellij.execution.testframework.sm.FileUrlProvider
import com.intellij.execution.testframework.sm.SMCustomMessagesParsing
import com.intellij.execution.testframework.sm.runner.OutputToGeneralTestEventsConverter
import com.intellij.execution.testframework.sm.runner.SMTRunnerConsoleProperties
import com.intellij.execution.testframework.sm.runner.events.TestFailedEvent
import com.intellij.execution.testframework.sm.runner.events.TestFinishedEvent
import com.intellij.execution.testframework.sm.runner.events.TestStartedEvent
import com.intellij.openapi.util.Key

internal class HapantaTestConsole(
    configuration: RunConfiguration,
    executor: Executor,
    private val locations: AssertionLocations,
) : SMTRunnerConsoleProperties(configuration, "Hapanta", executor), SMCustomMessagesParsing {

    override fun getTestLocator() = FileUrlProvider.INSTANCE

    override fun createTestEventsConverter(framework: String, properties: TestConsoleProperties) =
        HapantaTestEvents(framework, properties, locations)
}

internal class HapantaTestEvents(
    framework: String,
    properties: TestConsoleProperties,
    private val locations: AssertionLocations,
) : OutputToGeneralTestEventsConverter(framework, properties) {
    private val assertions = AssertionOutput(::report)

    override fun process(text: String, outputType: Key<*>) {
        // Preserve the console transcript. Source and assertion titles are not TeamCity service messages.
        fireOnUncapturedOutput(text, outputType)
        when (outputType) {
            ProcessOutputTypes.STDOUT -> assertions.append(text, error = false)
            ProcessOutputTypes.STDERR -> assertions.append(text, error = true)
        }
    }

    override fun flushBufferOnProcessTermination(exitCode: Int) {
        assertions.finish(exitCode)
        super.flushBufferOnProcessTermination(exitCode)
    }

    private fun report(result: AssertionOutput.Result) {
        val events = processor ?: return
        events.onTestStarted(TestStartedEvent(result.title, locations.location(result)))
        result.failure?.let { detail ->
            events.onTestFailure(TestFailedEvent(result.title, detail, detail, false, null, null))
        }
        events.onTestFinished(TestFinishedEvent(result.title, null))
    }
}
