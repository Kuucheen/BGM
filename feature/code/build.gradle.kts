plugins {
    id("bgm.feature")
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(libs.filekit)
    }
}
