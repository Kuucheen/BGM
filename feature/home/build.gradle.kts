plugins {
    id("bgm.feature")
}

kotlin {
    sourceSets.jvmTest.dependencies {
        // Needed for providing a signed-in account.
        implementation(libs.settings)
    }
}
