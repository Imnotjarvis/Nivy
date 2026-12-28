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
    // app -> feature -> widget -> ui:components -> navigation -> domain -> data -> data:model
    //     -> base
    maxHeight = 8
    restricted = arrayOf(
        // Lower layers never depend on higher ones.
        ":shared:.* -X> :(app|feature|widget):.*",
        ":shared:(?!ui:(?:components|testing) )[a-z:-]+ -X> :shared:ui:components",
        ":widget:.* -X> :(app|feature):.*",
        // Widgets don't depend on each other: what they share is in look, which depends on none.
        ":widget:.* -X> :widget:(?!look$).*",
        ".* -X> :app",
        // What tests share stays out of the app: only a testing module builds on another.
        ".*(?<!testing) -X> :shared:.*testing",
        // What reads notifications knows nothing else of Nivy, so it can't reach what goes online.
        ":shared:payment-reader -X> .*",
        // Features don't depend on each other; main and import-data keep their existing links.
        ":feature:(?!(?:main|import-data) )[a-z-]+ -X> :feature:.*",
        ":feature:main -X> :feature:(?!(?:accounts|home)$).*",
        ":feature:import-data -X> :feature:(?!onboarding$).*",
    )
}

// CI's test job saves the Gradle caches that every job starts from, and runs this after its tests
// to complete them: the tests bring only the libraries they use. One that only another job used was
// downloaded in every run, and that job failed when Maven Central answered "429 Too Many Requests".
// So this asks each module for the libraries of everything it can build, test or check, from the
// lists Gradle keeps of them: a new library or module needs no change here. Nor does a new plugin,
// unless it keeps its tools off those lists and only another job runs it. Today's two that do, the
// Android plugin's aapt2 and KSP's compiler, come with the tests.
allprojects {
    tasks.register("downloadLibraries") {
        val libraries = files(
            // The Android plugin creates most of the lists after this script runs.
            provider {
                configurations
                    .filter { it.isCanBeResolved && !it.hasOnlyFiles() }
                    .map { list ->
                        // Without this build's own modules, which would have to be built first.
                        list.incoming
                            .artifactView { componentFilter { it is ModuleComponentIdentifier } }
                            .files
                    }
            },
        )
        inputs.files(libraries)
        doLast { logger.lifecycle("${libraries.files.size} files") }
    }
}

// Hilt's hiltCompileOnly lists: classes this build would have to compile first, and no library.
fun Configuration.hasOnlyFiles(): Boolean =
    allDependencies.isNotEmpty() && allDependencies.none { it !is FileCollectionDependency }
