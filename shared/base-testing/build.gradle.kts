plugins {
    id("nivy.feature")
}

android {
    namespace = "com.nivy.base.testing"
}

dependencies {
    implementation(projects.shared.base)
}
