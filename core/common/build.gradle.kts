plugins {
    id("bgm.kmp.library")
}

kotlin {
    sourceSets.commonMain.dependencies {
        api(libs.okio)
    }
}
