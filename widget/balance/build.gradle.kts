plugins {
    id("nivy.widget")
    id("nivy.paparazzi")
}

android {
    namespace = "com.nivy.widget.balance"
}

dependencies {
    implementation(projects.shared.base)
    implementation(projects.shared.data.core)
    implementation(projects.shared.domain)
    implementation(projects.shared.ui.core)

    implementation(projects.shared.ui.components)
    implementation(projects.widget.look)
    implementation(libs.androidx.work)

    testImplementation(projects.shared.data.coreTesting)
    testImplementation(projects.shared.ui.testing)
}
