plugins {
    id("nivy.feature")
}

android {
    namespace = "com.nivy.paymentnotifications"
}

dependencies {
    implementation(projects.shared.base)
    implementation(projects.shared.data.core)
    implementation(projects.shared.domain)
    implementation(projects.shared.ui.core)
    implementation(projects.shared.ui.navigation)
    implementation(projects.shared.ui.components)
    // It shows what the accounts hold, a payment added or taken back too.
    implementation(projects.widget.balance)

    testImplementation(projects.shared.ui.testing)
}
