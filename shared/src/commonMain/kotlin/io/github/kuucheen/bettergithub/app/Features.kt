package io.github.kuucheen.bettergithub.app

import io.github.kuucheen.bettergithub.core.data.dataModule
import io.github.kuucheen.bettergithub.core.data.platformModule
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.core.ui.uiModule
import io.github.kuucheen.bettergithub.feature.actions.actionsFeature
import io.github.kuucheen.bettergithub.feature.auth.authFeature
import io.github.kuucheen.bettergithub.feature.code.codeFeature
import io.github.kuucheen.bettergithub.feature.copilot.copilotFeature
import io.github.kuucheen.bettergithub.feature.discussions.discussionsFeature
import io.github.kuucheen.bettergithub.feature.gists.gistsFeature
import io.github.kuucheen.bettergithub.feature.home.homeFeature
import io.github.kuucheen.bettergithub.feature.insights.insightsFeature
import io.github.kuucheen.bettergithub.feature.issues.issuesFeature
import io.github.kuucheen.bettergithub.feature.notifications.notificationsFeature
import io.github.kuucheen.bettergithub.feature.profile.profileFeature
import io.github.kuucheen.bettergithub.feature.projects.projectsFeature
import io.github.kuucheen.bettergithub.feature.pulls.pullsFeature
import io.github.kuucheen.bettergithub.feature.releases.releasesFeature
import io.github.kuucheen.bettergithub.feature.repo.repoFeature
import io.github.kuucheen.bettergithub.feature.reposettings.reposettingsFeature
import io.github.kuucheen.bettergithub.feature.search.searchFeature
import io.github.kuucheen.bettergithub.feature.settings.settingsFeature
import io.github.kuucheen.bettergithub.feature.social.socialFeature
import org.koin.core.module.Module

/** Every feature of the app. A new feature module only has to be added here. */
val features: List<Feature> = listOf(
    actionsFeature,
    authFeature,
    codeFeature,
    copilotFeature,
    discussionsFeature,
    gistsFeature,
    homeFeature,
    insightsFeature,
    issuesFeature,
    notificationsFeature,
    profileFeature,
    projectsFeature,
    pullsFeature,
    releasesFeature,
    repoFeature,
    reposettingsFeature,
    searchFeature,
    settingsFeature,
    socialFeature,
)

/** Everything a platform has to pass to Koin, next to its own implementation of [PlatformActions]. */
val appModules: List<Module> = listOf(platformModule, dataModule, uiModule) + features.map { it.module }
