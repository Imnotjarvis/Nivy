plugins {
    id("nivy.kotlin-android")
}

android {
    namespace = "com.nivy.data.core.testing"
}

dependencies {
    api(projects.shared.baseTesting)

    implementation(projects.shared.base)
    implementation(projects.shared.data.core)
}
