plugins {
    id("bgm.feature")
}

kotlin {
    sourceSets.jvmTest.dependencies {
        // Needed for creating an AccountManager.
        implementation(libs.settings)
    }
}
