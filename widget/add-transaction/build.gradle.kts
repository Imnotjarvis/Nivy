plugins {
    id("nivy.widget")
    id("nivy.paparazzi")
}

android {
    namespace = "com.nivy.widget.transaction"
}

dependencies {
    implementation(projects.shared.base)
    implementation(projects.shared.data.core)
    implementation(projects.shared.domain)
    implementation(projects.shared.ui.core)
    implementation(projects.widget.look)

    testImplementation(projects.shared.data.coreTesting)
    testImplementation(projects.shared.ui.testing)
}
