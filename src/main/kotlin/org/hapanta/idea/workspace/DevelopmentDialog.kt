package org.hapanta.idea.workspace

import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.Messages
import com.intellij.util.ui.JBUI
import org.hapanta.idea.toolchain.HapantaToolchain
import org.hapanta.idea.ui.DetailsPane

/**
 * Keep a review together with the command that produced it. Local operations require a
 * deliberate click and never enter command history or the persistent Run configuration list.
 */
internal class DevelopmentDialog(
    private val project: Project,
    private val profile: DevelopmentProfile,
    private val operation: DevelopmentOperation,
) : DialogWrapper(project) {
    private val details = DetailsPane().apply { preferredSize = JBUI.size(504, 256) }
    private var review: SchemaReview? = null
    private var finished = false

    init {
        require(operation in profile.operations)
        title = "Hapanta Local Development"
        setOKButtonText(operation.title)
        details.show(operation.title, profile.directory.toString()) {
            paragraph(operation.explanation)
            signature(operation.invocation)
            paragraph("This command uses files saved on disk.")
            if (operation == DevelopmentOperation.ENROLL) field("Rights", profile.rights.joinToString())
        }
        init()
    }

    override fun createCenterPanel() = details

    override fun doOKAction() {
        if (finished) return super.doOKAction()
        val plan = review
        if (plan != null && !confirmMigration(plan)) return
        val command = if (plan == null) operation else DevelopmentOperation.MIGRATE
        setOKActionEnabled(false)
        object : Task.Modal(project, command.title, false) {
            private var output = ""

            override fun run(indicator: ProgressIndicator) {
                val ide = this@DevelopmentDialog.project
                val directory = profile.directory
                val line = HapantaToolchain.command(ide, directory, command.arguments(directory))
                profile.checkCurrent()
                plan?.checkMarker(directory)
                val result = HapantaToolchain.capture(line, 120_000)
                output = listOf(result.stdout, result.stderr).filter(String::isNotBlank).joinToString("\n").trim()
            }

            override fun onSuccess() {
                val next = if (command == DevelopmentOperation.PLAN) SchemaReview.parse(output) else null
                if (next != null) display(next)
                else complete("${command.title} completed", output)
            }

            override fun onThrowable(error: Throwable) {
                complete("${command.title} failed", error.message.orEmpty())
            }

            override fun onCancel() {
                complete("Command interrupted", "Check the local state before trying again.")
            }
        }.queue()
    }

    private fun display(plan: SchemaReview) {
        review = plan
        details.show("Schema ${plan.previous} → ${plan.version}", profile.directory.toString()) {
            if (plan.destructive) paragraph("Warning — this migration includes destructive changes.")
            paragraph(plan.steps.joinToString("\n") { "•  $it" }.ifEmpty { "Schema is up to date." })
            paragraph(plan.rollback)
            field("Lock", plan.lock)
            field("Checksum", plan.checksum)
        }
        setCancelButtonText("Close")
        setOKButtonText("Apply Migration…")
        setOKActionEnabled(plan.steps.isNotEmpty())
    }

    private fun confirmMigration(plan: SchemaReview): Boolean {
        val message = buildString {
            append(DevelopmentOperation.MIGRATE.explanation)
            if (plan.destructive) append("\nThis migration includes destructive changes.")
        }
        return Messages.showOkCancelDialog(
            project, message, "Apply Reviewed Schema?", "Apply Migration", "Cancel", Messages.getWarningIcon(),
        ) == Messages.OK
    }

    private fun complete(heading: String, output: String) {
        finished = true
        details.show(heading, profile.directory.toString()) { signature(output) }
        setOKButtonText("Done")
        setOKActionEnabled(true)
        getButton(cancelAction)?.isVisible = false
    }
}
