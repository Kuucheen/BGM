plugins {
    id("bgm.kmp.compose")
}

kotlin {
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
