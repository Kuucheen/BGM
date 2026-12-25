plugins {
    id("bgm.kmp.library")
    id("bgm.graphql.schema")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.common)
            api(libs.apollo.api)
            api(libs.ktor.core)
            api(libs.serialization.json)
        }
        androidMain.dependencies { implementation(libs.ktor.okhttp) }
        jvmMain.dependencies { implementation(libs.ktor.okhttp) }
        commonTest.dependencies { implementation(libs.ktor.mock) }
        // Only there when the iOS targets are turned on.
        matching { it.name == "iosMain" }.configureEach { dependencies { implementation(libs.ktor.darwin) } }
    }
}
