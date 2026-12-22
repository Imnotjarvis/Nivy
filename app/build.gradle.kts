import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Properties

plugins {
    id("com.android.application")
    org.jetbrains.kotlin.plugin.compose
    id("dagger.hilt.android.plugin")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

// The version is the latest commit's: its date (UTC) names it, like 2026.11.04, and its time in
// minutes since 2024 numbers it, so a later commit's APK always installs over an earlier one's.
// Built without git (from a source archive), it's the one in libs.versions.toml.
val lastCommit: Instant? = runCatching {
    providers.exec { commandLine("git", "log", "-1", "--format=%ct") }
        .standardOutput.asText.get().trim().toLong()
}.getOrNull()?.let(Instant::ofEpochSecond)
val versionNameFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy.MM.dd").withZone(ZoneOffset.UTC)
val versionCodeEpoch: Instant = Instant.parse("2024-01-01T00:00:00Z")

// Release signing comes from an untracked keystore.properties at the repo root.
val keystoreProps = Properties().apply {
    val propsFile = rootProject.file("keystore.properties")
    if (propsFile.exists()) propsFile.inputStream().use { load(it) }
}

android {
    namespace = "com.nivy.wallet"
    compileSdk {
        version = release(libs.versions.compile.sdk.get().toInt()) {
            minorApiLevel = libs.versions.compile.minor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "com.ivy.wallet.offline"
        minSdk = libs.versions.min.sdk.get().toInt()
        targetSdk = libs.versions.target.sdk.get().toInt()
        versionName = lastCommit?.let(versionNameFormat::format) ?: libs.versions.version.name.get()
        versionCode = lastCommit?.let { Duration.between(versionCodeEpoch, it).toMinutes().toInt() }
            ?: libs.versions.version.code.get().toInt()
    }

    androidResources {
        // The app is in English only: other languages from libraries stay out too.
        localeFilters += "en"
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file("../debug.jks")
            storePassword = "IVY7834!DEbug"
            keyAlias = "debug"
            keyPassword = "IVY7834!DEbug"
        }

        create("release") {
            storeFile = keystoreProps.getProperty("storeFile")?.let { rootProject.file(it) }
            storePassword = keystoreProps.getProperty("storePassword")
            keyAlias = keystoreProps.getProperty("keyAlias")
            keyPassword = keystoreProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )

            isDebuggable = false
            isDefault = false

            signingConfig = signingConfigs.getByName("release")

            resValue("string", "app_name", "Nivy")
        }

        debug {
            isMinifyEnabled = false
            isShrinkResources = false

            isDebuggable = true
            isDefault = true

            signingConfig = signingConfigs.getByName("debug")

            applicationIdSuffix = ".debug"
            resValue("string", "app_name", "Nivy Debug")
        }

        create("demo") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )

            matchingFallbacks.add("release")

            isDebuggable = false
            isDefault = false

            signingConfig = signingConfigs.getByName("debug")

            applicationIdSuffix = ".debug"
            resValue("string", "app_name", "Nivy")
        }
    }

    // Kotlin's jvmTarget follows targetCompatibility under AGP 9 built-in Kotlin.
    val javaVersion = libs.versions.jvm.target.get()
    compileOptions {
        sourceCompatibility = JavaVersion.valueOf("VERSION_$javaVersion")
        targetCompatibility = JavaVersion.valueOf("VERSION_$javaVersion")
    }

    buildFeatures {
        compose = true
        buildConfig = true
        // Off by default since AGP 9; the build types set app_name with resValue.
        resValues = true
    }

    packaging {
        // Every native library comes prebuilt from a dependency; this project has no native code.
        // Stripping them needs the NDK, which nothing else here uses, so the build packaged them
        // unchanged and warned about it. Packaging them as they are is intended.
        jniLibs.keepDebugSymbols += "**/*.so"
    }

    lint {
        checkDependencies = true
        abortOnError = false
        checkReleaseBuilds = false
        lintConfig = rootProject.file("lint.xml")
    }
}

dependencies {
    implementation(projects.feature.balance)
    implementation(projects.feature.budgets)
    implementation(projects.feature.categories)
    implementation(projects.feature.editTransaction)
    implementation(projects.feature.exchangeRates)
    implementation(projects.feature.home)
    implementation(projects.feature.importData)
    implementation(projects.feature.insights)
    implementation(projects.feature.loans)
    implementation(projects.feature.main)
    implementation(projects.feature.onboarding)
    implementation(projects.feature.piechart)
    implementation(projects.feature.plannedPayments)
    implementation(projects.feature.quickAdd)
    implementation(projects.feature.reports)
    implementation(projects.feature.search)
    implementation(projects.feature.settings)
    implementation(projects.feature.simulator)
    implementation(projects.feature.transactions)
    implementation(projects.shared.base)
    implementation(projects.shared.data.core)
    implementation(projects.shared.domain)
    implementation(projects.shared.ui.core)
    implementation(projects.shared.ui.navigation)
    implementation(projects.shared.ui.components)
    implementation(projects.widget.addTransaction)
    implementation(projects.widget.balance)

    implementation(libs.bundles.kotlin)
    implementation(libs.bundles.kotlin.android)
    implementation(libs.bundles.arrow)
    implementation(libs.bundles.compose)
    implementation(libs.androidx.activity)
    implementation(libs.datastore)
    implementation(libs.androidx.biometrics)
    implementation(libs.androidx.splashscreen)

    implementation(libs.bundles.hilt)
    ksp(libs.hilt.compiler)

    implementation(libs.timber)
    implementation(libs.androidx.work)

    testImplementation(libs.bundles.testing)
    testImplementation(projects.shared.data.coreTesting)

    lintChecks(libs.slack.lint.compose)
    lintChecks(libs.google.lint.security)
}

// CI's test job runs this after its tests, with resolveDetektTools and for the same reason: the
// Gradle caches it saves then hold lint's own tools, the rules that lintChecks adds and that the
// libraries bring, and the Compose compiler's mapping tool for the minified demo build. The lint
// and demo jobs downloaded them from Maven Central every run, and failed when it answered "429 Too
// Many Requests". Every module's lint takes the same tools and rules as this one's.
tasks.register("resolveLintAndDemoTools") {
    val tools = files(
        configurations.named("androidLintTool"),
        configurations.named("lintChecks"),
        // Where a library has a version per platform, lint also asks for the desktop one.
        provider {
            configurations.getByName("debugLintChecksClasspath").incoming
                .artifactView { componentFilter { it is ModuleComponentIdentifier } }
                .files
        },
        configurations.named("composeMappingProducerClasspath"),
    )
    inputs.files(tools)
    doLast { logger.lifecycle("Lint's and the demo build's tools: ${tools.files.size} files") }
}
