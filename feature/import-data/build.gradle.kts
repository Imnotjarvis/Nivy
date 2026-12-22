plugins {
    id("nivy.feature")
}

android {
    namespace = "com.nivy.importdata"
}

dependencies {
    implementation(projects.feature.onboarding)
    implementation(projects.shared.base)
    implementation(projects.shared.data.core)
    implementation(projects.shared.domain)
    implementation(projects.shared.ui.core)
    implementation(projects.shared.ui.navigation)
    implementation(projects.shared.ui.components)

    testImplementation(projects.shared.ui.testing)
    testImplementation(libs.sqlite.jdbc)
}
