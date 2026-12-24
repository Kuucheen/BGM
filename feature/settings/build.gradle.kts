plugins {
    id("bgm.feature")
}

// Fonts and icons require that the app shows their license, so the texts in /licenses are packed into it.
val licenseTexts = tasks.register<Sync>("licenseTexts") {
    from(rootProject.layout.projectDirectory.dir("licenses")) { into("files") }
    into(layout.buildDirectory.dir("licenseTexts"))
}

compose.resources {
    packageOfResClass = "io.github.kuucheen.bettergithub.feature.settings.resources"
    customDirectory("commonMain", layout.dir(licenseTexts.map { it.destinationDir }))
}

kotlin {
    sourceSets.jvmTest.dependencies {
        // Needed for creating an AccountManager.
        implementation(libs.settings)
    }
}
