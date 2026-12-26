plugins {
    id("bgm.kmp.compose")
    id("bgm.graphql")
}

kotlin {
    sourceSets.androidMain.dependencies {
        implementation(libs.coil.gif)
    }
    sourceSets.commonMain.dependencies {
        implementation(projects.core.common)
        implementation(projects.core.network)
        implementation(projects.core.data)
        implementation(projects.core.designsystem)
        implementation(projects.core.navigation)
        api(libs.koin.core)
        api(libs.nav3.ui)
        implementation(libs.coil.network.ktor)
        implementation(libs.coil.svg)
        implementation(libs.koin.compose)
        implementation(libs.koin.compose.viewmodel)
    }
    sourceSets.commonTest.dependencies {
        implementation(libs.ktor.mock)
    }
}
