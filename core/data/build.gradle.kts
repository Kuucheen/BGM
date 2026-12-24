plugins {
    id("bgm.kmp.library")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.network)
            api(libs.koin.core)
            implementation(libs.settings)
        }
        androidMain.dependencies { implementation(libs.koin.android) }
        commonTest.dependencies { implementation(libs.ktor.mock) }
    }
}
