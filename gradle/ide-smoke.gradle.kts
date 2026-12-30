// Load the unmodified distribution alongside a test-only application starter.
val testIde = providers.gradleProperty("testIdeaHome")
val ideHome = testIde.orElse(providers.gradleProperty("ideaHome")).orElse(providers.environmentVariable("IDEA_HOME"))
// Keep each test host's IDE indexes and settings isolated.
val sandbox = layout.buildDirectory.dir(ideHome.map {
    "ideSmoke-" + file(it).resolve("build.txt").readText().trim().substringAfter('-')
})
val distribution = tasks.named<Zip>("buildPlugin")
val testClasses = the<SourceSetContainer>()["test"].output
val starter = tasks.register<Jar>("ideSmokeStarter") {
    archiveFileName.set("hapanta-smoke.jar")
    from(testClasses) { include("org/hapanta/idea/smoke/**") }
    from("examples") { into("org/hapanta/idea/smoke") }
    from("src/ideSmoke/resources")
}

val prepare = tasks.register<Sync>("prepareIdeSmoke") {
    dependsOn(distribution, starter)
    into(sandbox.map { it.dir("plugins") })
    from(distribution.flatMap { it.archiveFile }.map { zipTree(it) })
    from(starter) { into("HapantaSmoke/lib") }
}

tasks.register<Exec>("ideSmoke") {
    description = "Install the ZIP and run Hapanta checks in an isolated local IntelliJ IDEA."
    group = "verification"
    dependsOn(prepare)
    timeout.set(java.time.Duration.ofMinutes(8))

    doFirst {
        val root = sandbox.get().asFile
        root.resolve("result.txt").delete()
        val ide = file(ideHome.orNull ?: error("Set IDEA_HOME or -PideaHome to an installed IntelliJ IDEA."))
        val launcher = listOf("bin/idea64.exe", "bin/idea.sh", "MacOS/idea").map(ide::resolve).firstOrNull(File::isFile)
            ?: error("Cannot find the IntelliJ launcher under $ide.")
        val properties = root.resolve("idea.properties")
        properties.writeText(buildString {
            for (name in listOf("config", "plugins", "system", "log")) {
                val dir = root.resolve(name).apply { mkdirs() }
                appendLine("idea.$name.path=${dir.invariantSeparatorsPath}")
            }
            appendLine("idea.suppress.statistics.report=true")
            // IDEA 2026.3 separates VCS and native process services from the core platform.
            val plugins = listOf(
                "org.hapanta.smoke", "org.hapanta.language", "intellij.testRunner.plugin",
                "com.intellij.platform.vcs", "com.intellij.modules.pty4j",
            )
            appendLine("idea.load.plugins.id=" + plugins.joinToString(","))
            appendLine("idea.initially.ask.config=false")
            appendLine("ide.experimental.ui.onboarding=false")
            appendLine("ide.show.tips.on.startup.default.value=false")
        })
        environment("IDEA_PROPERTIES", properties.absolutePath)
        commandLine(launcher.absolutePath, "hapanta-smoke", root.absolutePath)
    }
    doLast {
        val result = sandbox.get().file("result.txt").asFile
        check(result.isFile && result.readText().trim() == "HAPANTA_IDE_CHECKS_PASSED") {
            "The isolated IDE did not confirm the checks. See ${sandbox.get()}/log/idea.log."
        }
        val log = sandbox.get().file("log/idea.log").asFile.readText().substringAfterLast(" IDE STARTED ")
        val error = log.lineSequence().firstOrNull {
            " SEVERE - " in it || " ERROR - " in it || "UI was frozen for" in it
        }
        check(error == null) { "IDE error during smoke checks ($error). See ${sandbox.get()}/log/idea.log." }
    }
}
