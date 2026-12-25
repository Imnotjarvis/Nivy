plugins {
    id("nivy.feature")
    id("nivy.integration.testing")
}

android {
    namespace = "com.nivy.domain"
}

dependencies {
    // What it hands over is what this module's functions take.
    api(projects.shared.paymentReader)

    implementation(projects.shared.base)
    implementation(projects.shared.data.core)

    implementation(libs.androidx.work)
    implementation(libs.datastore)

    testImplementation(projects.shared.data.coreTesting)
    testImplementation(projects.shared.data.modelTesting)
    // Reads the export as another program would; the app has a reader of its own.
    testImplementation(libs.opencsv)

    androidTestImplementation(libs.bundles.integration.testing)
    // The instrumented tests open a real database; the module's own code goes through the repositories.
    androidTestImplementation(libs.room.runtime)
    // The exchange-rate test reads a recorded response through Ktor's mock engine, not the network
    androidTestImplementation(libs.bundles.ktor)
    androidTestImplementation(libs.ktor.client.mock)
    androidTestImplementation(libs.mockk.android)
}
