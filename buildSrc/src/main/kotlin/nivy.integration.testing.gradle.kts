plugins {
    id("nivy.feature")
}

android {
    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    packaging {
        // Every native library comes prebuilt from a dependency; this project has no native code.
        // Stripping them needs the NDK, which nothing else here uses, so the build packaged them
        // unchanged and warned about it. Packaging them as they are is intended.
        jniLibs.keepDebugSymbols += "**/*.so"
        resources.pickFirsts.apply {
            add("win32-x86-64/attach_hotspot_windows.dll")
            add("win32-x86/attach_hotspot_windows.dll")
            add("META-INF/**")
            add("xsd/catalog.xml")
        }
    }
}

dependencies {
    androidTestImplementation(libs.bundles.integration.testing)
    // hilt-work asks for WorkManager 2.3.4, which crashes as it starts on Android 12 and newer (a
    // PendingIntent without FLAG_IMMUTABLE). The app gets a current WorkManager, but a module's
    // test APK got that one, and its process crashed before the first test: none ever ran.
    androidTestImplementation(libs.androidx.work)
}

// CI's test job runs this after its tests, with resolveDetektTools and for the same reason: the
// Gradle caches it saves then hold the libraries of this module's instrumented tests, and those of
// the Android plugin's runner that starts them. The lint job reads these tests, the build job
// builds them and the device job runs them; each downloaded its libraries from Maven Central every
// run, and lint and device failed when it answered "429 Too Many Requests". Only downloaded
// libraries: this build's own modules on these classpaths would have to be built first.
tasks.register("resolveInstrumentedTestLibraries") {
    val libraries = files(
        listOf(
            "debugAndroidTestCompileClasspath",
            "debugAndroidTestRuntimeClasspath",
            "unified-test-platform-gradle-work-action",
        ).map { name ->
            // The Android plugin creates a variant's configurations after this script runs.
            provider {
                configurations.getByName(name).incoming
                    .artifactView { componentFilter { it is ModuleComponentIdentifier } }
                    .files
            }
        },
    )
    inputs.files(libraries)
    doLast { logger.lifecycle("The instrumented tests' libraries: ${libraries.files.size} files") }
}
