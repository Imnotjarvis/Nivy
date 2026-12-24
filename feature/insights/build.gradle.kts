plugins {
    id("nivy.feature")
}

android {
    namespace = "com.nivy.insights"
}

dependencies {
    implementation(projects.shared.base)
    implementation(projects.shared.data.core)
    implementation(projects.shared.domain)
    implementation(projects.shared.ui.core)
    implementation(projects.shared.ui.navigation)
    implementation(projects.shared.ui.components)

    testImplementation(projects.shared.ui.testing)
    // The full chat's mock-up: the A2UI renderer for Compose, alpha, in the tests alone.
    testImplementation("androidx.a2ui:a2ui-engine:1.0.0-alpha03")
    testImplementation("androidx.a2ui.compose:compose-ui:1.0.0-alpha03")
}
