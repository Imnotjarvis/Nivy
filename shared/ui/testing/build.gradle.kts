plugins {
    id("nivy.feature")
}

android {
    namespace = "com.nivy.ui.testing"
}

dependencies {
    implementation(projects.shared.base)
    implementation(projects.shared.data.model)
    implementation(projects.shared.domain)
    implementation(projects.shared.ui.core)

    // for this module we need test deps as "implementation" and not only "testImplementation"
    // because it'll be added as "testImplementation"
    implementation(libs.bundles.testing)
    implementation(libs.paparazzi)
    // Molecule 2 ships no Gradle plugin; ComposeViewModelTest uses its runtime directly.
    implementation(libs.cashapp.molecule.runtime)
}
