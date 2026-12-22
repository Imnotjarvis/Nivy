// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    // Run with:
    // ./gradlew detekt // Simple report in the console
    // ./gradlew detektFormat // To check with enabled auto-correction
    id("nivy.detekt")
    id("com.jraska.module.graph.assertion")
}

// Kotlin warnings fail the build, the compiler's extra ones too, such as a variable nothing reads.
// Each one carries its diagnostic name, e.g. [DEPRECATION], so CI can group them.
subprojects {
    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
        compilerOptions.allWarningsAsErrors.set(true)
        compilerOptions.extraWarnings.set(true)
        compilerOptions.freeCompilerArgs.add("-Xrender-internal-diagnostic-names")
    }
}

// Hilt reads the Kotlin metadata of the classes it puts together with the reader its compiler was
// built with, and a reader knows the Kotlin versions up to the one after its own. Hilt 2.61's is
// 2.3.21: it stops at Kotlin 2.4, and failed the app's build on classes compiled by Kotlin 2.5.
// So where Hilt's processors run, the reader is at least the one of the Kotlin version in use.
subprojects {
    configurations.matching { it.name.startsWith("hiltAnnotationProcessor") }.configureEach {
        project.dependencies.constraints.add(name, libs.kotlin.metadata.jvm) {
            because("Hilt's own reader can't read classes compiled by a newer Kotlin")
        }
    }
}

// Vulnerable libraries the build tools pull in are raised to patched versions.
apply(from = "gradle/minimum-versions.gradle.kts")

// Module dependency rules, checked in CI by ./gradlew :assertModuleGraph.
// The rules are regexes over "consumer -X> dependency" (api and implementation only).
moduleGraphAssert {
    // app -> feature -> widget -> ui:components -> navigation -> ui:core -> domain -> data
    //     -> data:model -> base
    maxHeight = 9
    restricted = arrayOf(
        // Lower layers never depend on higher ones.
        ":shared:.* -X> :(app|feature|widget):.*",
        ":shared:(?!ui:components)[a-z:-]+ -X> :shared:ui:components",
        ":widget:.* -X> :(app|feature):.*",
        ".* -X> :app",
        // Features don't depend on each other; main and import-data keep their existing links.
        ":feature:(?!(?:main|import-data) )[a-z-]+ -X> :feature:.*",
        ":feature:main -X> :feature:(?!(?:accounts|home)$).*",
        ":feature:import-data -X> :feature:(?!onboarding$).*",
    )
}

// CI's test job saves the Gradle caches every job restores, when its tests pass. It runs this
// after them, best effort, so the caches hold detekt's own tools too: the checks job downloaded
// them every run.
tasks.register("resolveDetektTools") {
    val tools = files(configurations.named("detekt"), configurations.named("detektPlugins"))
    inputs.files(tools)
    doLast { logger.lifecycle("Detekt's tools: ${tools.files.size} files") }
}
