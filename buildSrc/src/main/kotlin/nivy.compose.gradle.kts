plugins {
    org.jetbrains.kotlin.plugin.compose
    id("nivy.module")
}

android {
    // Compose
    buildFeatures {
        compose = true
    }

    lint {
        abortOnError = false
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    implementation(libs.bundles.compose)

    lintChecks(libs.slack.lint.compose)
}
