plugins {
    id("nivy.kotlin-android")
}

android {
    namespace = "com.nivy.data.model"
}

dependencies {
    api(projects.shared.base)

    // For @Immutable alone: no screen is drawn here.
    implementation(libs.compose.runtime)
}
