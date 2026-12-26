import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
    id("bgm.kmp.compose")
}

kotlin {
    // What the Xcode project in iosApp links. There are only such targets when iOS is turned on.
    targets.withType<KotlinNativeTarget>().configureEach {
        binaries.framework {
            baseName = "Shared"
            isStatic = true
            binaryOption("bundleId", "io.github.kuucheen.bettergithub.shared")
        }
    }
    sourceSets {
        commonMain.dependencies {
            api(projects.core.common)
            api(projects.core.network)
            api(projects.core.data)
            api(projects.core.designsystem)
            api(projects.core.navigation)
            api(projects.core.ui)
            // The platform apps provide OAuthConfig and AppInfo.
            api(projects.feature.auth)
            api(projects.feature.settings)
            // The platform apps draw the widgets.
            api(projects.feature.widgets)
            implementation(projects.feature.actions)
            implementation(projects.feature.code)
            implementation(projects.feature.copilot)
            implementation(projects.feature.discussions)
            implementation(projects.feature.gists)
            implementation(projects.feature.home)
            implementation(projects.feature.insights)
            implementation(projects.feature.issues)
            implementation(projects.feature.notifications)
            implementation(projects.feature.profile)
            implementation(projects.feature.projects)
            implementation(projects.feature.pulls)
            implementation(projects.feature.releases)
            implementation(projects.feature.repo)
            implementation(projects.feature.reposettings)
            implementation(projects.feature.search)
            implementation(projects.feature.social)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.lifecycle.nav3)
        }
        jvmTest.dependencies {
            implementation(projects.core.testing)
            implementation(libs.settings)
            implementation(kotlin("reflect"))
        }
    }
}
