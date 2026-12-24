plugins {
    id("bgm.kmp.compose")

}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(projects.core.common)
        implementation(projects.core.network)
        implementation(projects.core.data)
        implementation(projects.core.designsystem)
        implementation(projects.core.navigation)
        implementation(projects.core.ui)
        implementation(libs.koin.compose)
    }
    sourceSets.jvmTest.dependencies {
        implementation(projects.core.testing)
    }
}
