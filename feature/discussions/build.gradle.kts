plugins {
    id("bgm.feature")
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(projects.core.conversation)
    }
}
