plugins {
    // Without Compose: the systems draw widgets themselves, this module only decides what is on them.
    id("bgm.kmp.library")
    id("bgm.graphql")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common)
            implementation(projects.core.network)
            implementation(projects.core.data)
        }
        jvmTest.dependencies {
            implementation(libs.ktor.mock)
            implementation(libs.settings)
        }
    }
}
