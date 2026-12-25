plugins {
    id("bgm.kmp.compose")
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(projects.core.common)
        api(libs.nav3.ui)
    }
}
