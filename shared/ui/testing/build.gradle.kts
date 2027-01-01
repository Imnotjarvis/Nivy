plugins {
    id("nivy.feature")
}

android {
    namespace = "com.nivy.ui.testing"
}

dependencies {
    api(projects.shared.baseTesting)

    implementation(projects.shared.base)
    implementation(projects.shared.data.core)
    implementation(projects.shared.data.model)
    implementation(projects.shared.domain)
    implementation(projects.shared.ui.components)
    implementation(projects.shared.ui.core)
    implementation(projects.shared.ui.navigation)

    // for this module we need test deps as "implementation" and not only "testImplementation"
    // because it'll be added as "testImplementation"
    implementation(libs.bundles.testing)
    implementation(libs.paparazzi)
    // Molecule 2 ships no Gradle plugin; ComposeViewModelTest uses its runtime directly.
    implementation(libs.cashapp.molecule.runtime)
}
