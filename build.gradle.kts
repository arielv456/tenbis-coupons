import dev.detekt.gradle.extensions.DetektExtension

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.spotless)
    alias(libs.plugins.detekt) apply false
}

// Formatter: ktlint through Spotless, rules in .editorconfig.
//   ./gradlew spotlessApply   formats every Kotlin file
//   ./gradlew spotlessCheck   fails if a file is not formatted (part of `check`)
// ktlint wraps lines to 140 where it can. With its max-line-length rule off it would ignore the
// limit altogether, so the rule stays on, but a line it cannot wrap does not fail the format:
// detekt's MaxLineLength reports those.
fun com.diffplug.gradle.spotless.FormatExtension.allowUnwrappableLongLines() =
    suppressLintsFor {
        step = "ktlint"
        shortCode = "standard:max-line-length"
    }

// Spotless does not reliably pass .editorconfig through to ktlint, so the ktlint settings are set
// here too. Keep them the same as in .editorconfig (which the IDE reads).
val ktlintWrapping =
    mapOf(
        "ktlint_code_style" to "ktlint_official",
        "max_line_length" to "140",
        "ktlint_function_naming_ignore_when_annotated_with" to "Composable",
        "ktlint_standard_when-entry-bracing" to "disabled",
        "ktlint_standard_blank-line-between-when-conditions" to "disabled",
        "ktlint_function_signature_rule_force_multiline_when_parameter_count_greater_or_equal_than" to "unset",
        "ktlint_class_signature_rule_force_multiline_when_parameter_count_greater_or_equal_than" to "unset",
        "ktlint_chain_method_rule_force_multiline_when_chain_operator_count_greater_or_equal_than" to "unset",
    )

spotless {
    kotlin {
        target("**/src/**/*.kt")
        targetExclude("**/build/**")
        ktlint(libs.versions.ktlint.get()).setEditorConfigPath(rootProject.file(".editorconfig")).editorConfigOverride(ktlintWrapping)
        allowUnwrappableLongLines()
    }
    kotlinGradle {
        target("*.gradle.kts", "**/*.gradle.kts")
        targetExclude("**/build/**")
        ktlint(libs.versions.ktlint.get()).setEditorConfigPath(rootProject.file(".editorconfig")).editorConfigOverride(ktlintWrapping)
        allowUnwrappableLongLines()
    }
}

// Static analysis: detekt with the Compose rules, config in config/detekt/detekt.yml.
// It runs with type resolution (some rules, such as LongParameterList and `!!`, need it):
// `detektMain` + `detektTest` in the JVM modules, `detektDebug` + `detektDebugUnitTest` in the app.
// The plain `detekt` task (no types) is off. Each task keeps a baseline (detekt-baseline-<task>.xml)
// of the findings that were there before detekt came in; anything new fails `check`.
// Regenerate a baseline only to drop fixed entries: ./gradlew detektBaselineMain detektBaselineTest
//   :app:detektBaselineDebug :app:detektBaselineDebugUnitTest
subprojects {
    if (name == "baselineprofile" || !buildFile.exists()) return@subprojects
    apply(
        plugin =
            rootProject.libs.plugins.detekt
                .get()
                .pluginId,
    )
    extensions.configure<DetektExtension> {
        buildUponDefaultConfig.set(true)
        parallel.set(true)
        config.setFrom(rootProject.file("config/detekt/detekt.yml"))
        baseline.set(file("detekt-baseline.xml"))
    }
    dependencies {
        add("detektPlugins", rootProject.libs.compose.rules.detekt)
    }
    tasks.named("detekt") { enabled = false }
    val typed = if (name == "app") listOf("detektDebug", "detektDebugUnitTest") else listOf("detektMain", "detektTest")
    tasks.matching { it.name == "check" }.configureEach { dependsOn(typed) }
    // detekt reads the classes KSP (Hilt) generates; Gradle wants that order spelled out.
    if (name == "app") {
        tasks.matching { it.name.startsWith("detekt") && it.name.contains("Debug") }.configureEach {
            dependsOn("kspDebugKotlin")
            if (name.endsWith("UnitTest")) dependsOn("kspDebugUnitTestKotlin")
        }
    }
}

// File length: no Kotlin file over MAX_FILE_LINES lines. Files that were already longer are listed
// in config/file-length-baseline.txt with their length then, and may only get shorter.
val checkFileLength by tasks.registering {
    group = "verification"
    description = "Fails if a Kotlin source file is longer than allowed."
    val maxLines = 300
    val sources =
        fileTree(rootDir) {
            include("**/src/main/**/*.kt")
            exclude("**/build/**")
        }
    val baselineFile = file("config/file-length-baseline.txt")
    inputs.files(sources)
    inputs.file(baselineFile)
    doLast {
        val allowed =
            baselineFile
                .readLines()
                .map { it.substringBefore('#').trim() }
                .filter { it.isNotEmpty() }
                .associate { line -> line.substringBeforeLast(' ').trim() to line.substringAfterLast(' ').toInt() }
        val tooLong =
            sources.files
                .mapNotNull { file ->
                    val path = file.relativeTo(rootDir).invariantSeparatorsPath
                    val lines = file.readLines().size
                    val limit = maxOf(maxLines, allowed[path] ?: 0)
                    if (lines > limit) "$path: $lines lines (limit $limit)" else null
                }.sorted()
        if (tooLong.isNotEmpty()) {
            throw GradleException(
                "Kotlin files over the length limit. Split them by responsibility (one job per file):\n" +
                    tooLong.joinToString("\n") { "  $it" },
            )
        }
    }
}

// `./gradlew check` runs `check` in every module too (tests, detekt, Android Lint); the root adds
// formatting and file length.
tasks.named("check") {
    dependsOn("spotlessCheck", checkFileLength)
}
