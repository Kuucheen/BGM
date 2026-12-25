plugins {
    id("bgm.feature")
}

kotlin {
    sourceSets.jvmTest.dependencies {
        // Needed for keeping recent searches of tests in memory.
        implementation(libs.settings)
    }
}
