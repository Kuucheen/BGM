plugins {
    id("bgm.feature")
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(libs.filekit)
    }
    sourceSets.jvmTest.dependencies {
        implementation(libs.settings)
    }
}
