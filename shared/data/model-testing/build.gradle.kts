plugins {
    id("nivy.kotlin-android")
}

android {
    namespace = "com.nivy.data.model.testing"
}

dependencies {
    implementation(projects.shared.data.model)

    implementation(libs.bundles.testing)
}
