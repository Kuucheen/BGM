pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "better-github-mobile"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":androidApp")
include(":shared")

// Every directory below core/ and feature/ with a build file is a module.
listOf("core", "feature").forEach { group ->
    rootDir.resolve(group).listFiles()
        ?.filter { it.resolve("build.gradle.kts").isFile }
        ?.sortedBy { it.name }
        ?.forEach { include(":$group:${it.name}") }
}
