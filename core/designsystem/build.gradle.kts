plugins {
    id("bgm.kmp.compose")
}

kotlin {
    android {
        androidResources.enable = true
    }
    sourceSets.commonMain.dependencies {
        implementation(projects.core.common)
    }
}

compose.resources {
    packageOfResClass = "io.github.kuucheen.bettergithub.core.designsystem.resources"
}
