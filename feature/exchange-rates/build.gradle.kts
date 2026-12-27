plugins {
    id("nivy.feature")
}

android {
    namespace = "com.nivy.exchangerates"
}

dependencies {
    implementation(projects.shared.base)
    implementation(projects.shared.data.core)
    implementation(projects.shared.domain)
    implementation(projects.shared.ui.core)
    implementation(projects.shared.ui.navigation)
    implementation(projects.shared.ui.components)

    testImplementation(projects.shared.data.coreTesting)
    testImplementation(projects.shared.ui.testing)
}
