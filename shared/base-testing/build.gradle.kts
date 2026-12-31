plugins {
    id("nivy.kotlin-android")
}

android {
    namespace = "com.nivy.base.testing"
}

dependencies {
    implementation(projects.shared.base)
}
