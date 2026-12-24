plugins {
    id("bgm.kmp.compose")
}

kotlin {
    sourceSets.jvmMain.dependencies {
        implementation(projects.core.common)
        implementation(projects.core.network)
        implementation(projects.core.data)
        implementation(projects.core.designsystem)
        implementation(projects.core.navigation)
        implementation(projects.core.ui)
        implementation(libs.koin.compose)
        implementation(libs.lifecycle.nav3)
        implementation(libs.ktor.core)
        implementation(compose.desktop.currentOs)
        api(libs.compose.ui.test)
        api(libs.coroutines.test)
        // Compose tests run on the AWT thread, which this makes Dispatchers.Main.
        implementation(libs.coroutines.swing)
        implementation(kotlin("test"))
    }
}
