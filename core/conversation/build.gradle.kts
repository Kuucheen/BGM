plugins {
    id("bgm.kmp.compose")
    id("bgm.graphql")
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(projects.core.common)
        implementation(projects.core.network)
        implementation(projects.core.data)
        implementation(projects.core.designsystem)
        implementation(projects.core.navigation)
        implementation(projects.core.ui)
        implementation(projects.core.markup)
        implementation(libs.koin.compose)
        implementation(libs.koin.compose.viewmodel)
    }
    sourceSets.commonTest.dependencies { implementation(libs.ktor.mock) }
    sourceSets.jvmTest.dependencies {
        implementation(projects.core.testing)
    }
}
