import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.HostTestBuilder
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
            proguardFile(getDefaultProguardFile("proguard-android-optimize.txt"))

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

            // An app of its own, beside Nivy, which a phone updates only with Nivy's own key.
            applicationIdSuffix = ".test"
            resValue("string", "app_name", "Nivy Debug")
        }

        create("demo") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFile(getDefaultProguardFile("proguard-android-optimize.txt"))

            matchingFallbacks.add("release")

            isDebuggable = false
            isDefault = false

            // CI signs it again with Nivy's own key (scripts/signApk.sh).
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

// The unit tests are given the manifest that's installed, with what every module adds to it
// (PaymentReaderProcessTest).
class MergedManifest(
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    val file: Provider<RegularFile>,
) : CommandLineArgumentProvider {
    override fun asArguments() = listOf("-DmergedManifest=${file.get().asFile}")
}

androidComponents {
    onVariants { variant ->
        variant.hostTests[HostTestBuilder.UNIT_TEST_TYPE]?.configureTestTask {
            it.jvmArgumentProviders += MergedManifest(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
        }
    }
}

// NumbersWrittenOneWayTest reads the code and the texts of every module: a change to a text alone, which
// the tests' classes don't have, runs it again too, rather than take its last result from the cache.
tasks.withType<Test>().configureEach {
    val main = rootProject.subprojects.map { module ->
        fileTree(module.file("src/main")) { include("**/*.kt", "res/values*/*.xml") }
    }
    inputs.files(main).withPropertyName("everyModulesMain").withPathSensitivity(PathSensitivity.RELATIVE)
}

// The launcher's shortcuts, with the app's own ID written in: Android reads them with its own
// resources, so it can't be a string of the app's. The app gets the file written here instead of
// the one in res, which stays there for lint: it doesn't read what the build writes, and would
// take the shortcuts' icons for unused.
@CacheableTask
abstract class LauncherShortcuts : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val shortcuts: RegularFileProperty

    @get:Input
    abstract val applicationId: Property<String>

    @get:OutputDirectory
    abstract val resources: DirectoryProperty

    @TaskAction
    fun write() {
        val written = shortcuts.get().asFile.readText().replace("\${applicationId}", applicationId.get())
        resources.file("xml/shortcuts.xml").get().asFile.apply { parentFile.mkdirs() }.writeText(written)
    }
}

androidComponents {
    onVariants { variant ->
        val task = tasks.register<LauncherShortcuts>("${variant.name}LauncherShortcuts") {
            shortcuts = layout.projectDirectory.file("src/main/res/xml/shortcuts.xml")
            applicationId = variant.applicationId
        }
        variant.sources.res?.addGeneratedSourceDirectory(task, LauncherShortcuts::resources)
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
    implementation(projects.feature.paymentNotifications)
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
