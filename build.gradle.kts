import org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    kotlin("jvm") version "2.5.0"
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "org.hapanta"
version = "1.0.0"

repositories {
    mavenCentral()
    intellijPlatform { defaultRepositories() }
}

val localIde = providers.gradleProperty("ideaHome").orElse(providers.environmentVariable("IDEA_HOME"))
val testIde = providers.gradleProperty("testIdeaHome").orElse(localIde)

// Each line has its own binary DAP API. Compile the matching adapter and constrain installation to that line.
val ideaVersions = mapOf("262" to "2026.2.0.1", "263" to "2026.3.2")
val platform = localIde.map { home ->
    file(home).resolve("build.txt").readText().trim().substringAfter('-').substringBefore('.')
}.orElse(providers.gradleProperty("platform")).getOrElse("262")
val ideaVersion = requireNotNull(ideaVersions[platform]) { "Choose an IDEA build from ${ideaVersions.values}." }

dependencies {
    intellijPlatform {
        if (localIde.isPresent) local(localIde.get()) else intellijIdea(ideaVersion)
        bundledModule("intellij.platform.dap")
        bundledPlugin("intellij.testRunner.plugin")
        pluginVerifier("1.411")
    }

    testImplementation(platform("org.junit:junit-bom:6.0.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin {
    sourceSets.main { kotlin.srcDir("src/idea$platform/kotlin") }
    jvmToolchain(25)
    compilerOptions {
        jvmDefault.set(JvmDefaultMode.NO_COMPATIBILITY)
        languageVersion.set(KotlinVersion.KOTLIN_2_4)
        apiVersion.set(KotlinVersion.KOTLIN_2_4)
    }
}

intellijPlatform {
    pluginVerification {
        ides {
            if (testIde.isPresent) local(testIde) else current()
        }
    }

    pluginConfiguration {
        ideaVersion {
            sinceBuild = platform
            untilBuild = "$platform.*"
        }
    }
}

tasks.buildPlugin {
    archiveClassifier.set("idea-" + ideaVersion.split('.').take(2).joinToString("."))
}

// All dependencies are bundled with IDEA. Do not fetch unrelated Marketplace plugins.
tasks.verifyPlugin {
    offline.set(true)
}

tasks.processResources {
    from(files("LICENSE", "NOTICE")) { into("META-INF") }
    from("LICENSES") { into("META-INF/LICENSES") }
}

tasks.test {
    useJUnitPlatform()
    val checkRelease = providers.gradleProperty("withHapanta").isPresent
    systemProperty("hapanta.test.release", checkRelease)
    if (checkRelease) outputs.upToDateWhen { false }
}

tasks.register<Zip>("sourceDistribution") {
    group = "distribution"
    description = "Package the source project, documentation, examples and Gradle wrapper."
    archiveClassifier = "sources"
    destinationDirectory = layout.buildDirectory.dir("sources")
    into("${project.name}-${project.version}") {
        // Gradle filters Git policy files by name. Add their text without changing global file filters.
        for (name in listOf(".gitattributes", ".gitignore")) {
            from(resources.text.fromString(file(name).readText()).asFile()) { rename { name } }
        }
        from(projectDir) {
            include(".editorconfig", ".github/workflows/**")
            include("*.gradle.kts", "gradle.properties", "gradle/**", "gradlew", "gradlew.bat")
            include("LICENSE", "LICENSES/**", "NOTICE", "README.md", "CONTRIBUTING.md")
            include("src/**", "examples/**", "docs/**")
            filesMatching("gradlew") { permissions { unix("rwxr-xr-x") } }
        }
    }
}

apply(from = "gradle/ide-smoke.gradle.kts")
