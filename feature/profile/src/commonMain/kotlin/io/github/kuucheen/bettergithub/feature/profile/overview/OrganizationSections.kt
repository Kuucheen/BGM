package io.github.kuucheen.bettergithub.feature.profile.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LanguageDot
import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.OrganizationProfile

@Composable
internal fun OrganizationPeople(organization: OrganizationProfile) {
    val navigator = LocalNavigator.current
    val people = organization.membersWithRole.nodes.orEmpty().filterNotNull()
    if (people.isEmpty()) return
    Column(Modifier.padding(top = 8.dp)) {
        SectionHeader("People", count = organization.membersWithRole.totalCount) {
            LinkText("View all", { navigator.navigate(Route.OrgPeople(organization.login)) })
        }
        Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            people.forEach { Avatar(it.avatarUrl, it.login, size = 40.dp, onClick = { navigator.navigate(Route.User(it.login)) }) }
        }
    }
}

@Composable
internal fun TopLanguages(organization: OrganizationProfile) {
    val languages = topLanguages(organization.repositories.nodes.orEmpty().map { it?.primaryLanguage })
    if (languages.isEmpty()) return
    Column(Modifier.padding(top = 8.dp)) {
        SectionHeader("Top languages")
        FlowRow(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp), Arrangement.spacedBy(8.dp)) {
            languages.forEach { LanguageDot(it.name, it.color) }
        }
    }
}
