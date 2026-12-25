plugins {
    id("bgm.kmp.compose")
    id("bgm.graphql")
}

kotlin {
    android {
        androidResources.enable = true
    }
    sourceSets.commonMain.dependencies {
        implementation(projects.core.common)
        implementation(projects.core.network)
        implementation(projects.core.data)
        implementation(projects.core.designsystem)
        implementation(projects.core.navigation)
        implementation(projects.core.ui)
        implementation(libs.koin.compose)
        implementation(libs.koin.compose.viewmodel)
        implementation(libs.coil.svg)
        implementation(libs.ksoup)
    }
    sourceSets.jvmTest.dependencies {
        implementation(projects.core.testing)
    }
}

compose.resources {
    packageOfResClass = "io.github.kuucheen.bettergithub.core.markup.resources"
}
