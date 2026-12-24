plugins {
    id("bgm.kmp.compose")
}

kotlin {
    sourceSets.commonMain.dependencies {
        api(libs.nav3.ui)
    }
}
