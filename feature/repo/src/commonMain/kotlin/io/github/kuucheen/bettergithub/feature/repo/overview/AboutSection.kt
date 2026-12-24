package io.github.kuucheen.bettergithub.feature.repo.overview

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.AvatarStack
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.CounterLabel
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.ProgressBar
import io.github.kuucheen.bettergithub.core.designsystem.ProgressSegment
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.navigation.SearchType
import io.github.kuucheen.bettergithub.core.network.graphql.type.DeploymentState
import io.github.kuucheen.bettergithub.core.ui.LanguageDot
import io.github.kuucheen.bettergithub.core.ui.parseHexColor
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoDetailsQuery
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoOverviewQuery

private const val MAX_ENVIRONMENTS = 3

/**
 * What github.com lists in the sidebar: releases, packages, deployments, contributors, languages and properties.
 * It comes before the README here, because on a phone nobody would scroll past a long one to find it.
 */
@Composable
internal fun AboutSection(repository: RepoOverviewQuery.Repository, details: RepoDetailsQuery.Repository?, model: RepoModel) {
    val contributors by model.contributors.state.collectAsStateWithLifecycle()
    val repo = repository.id()
    val canWrite = rememberRepoHeader(repo)?.canWrite == true
    val sections = buildList<@Composable ColumnScope.() -> Unit> {
        if (details != null && (details.releases.totalCount > 0 || canWrite)) add { Releases(repo, details) }
        if (details != null && details.packages.totalCount > 0) add { Packages(repo, details.packages.totalCount) }
        if (details != null && details.deployments.totalCount > 0) add { Deployments(repo, details) }
        contributors.valueOrNull?.takeIf { it.isNotEmpty() }?.let { people -> add { Contributors(repo, people) } }
        val properties = details?.repositoryCustomPropertyValues?.nodes.orEmpty().filterNotNull()
        if (properties.isNotEmpty()) add { Properties(properties) }
        val languages = languageShares(details?.languages)
        if (languages.isNotEmpty()) add { Languages(repo, languages) }
    }
    if (sections.isEmpty()) return
    BorderBox(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)) {
        sections.forEachIndexed { index, section ->
            if (index > 0) Divider()
            section()
        }
    }
}

@Composable
private fun AboutRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    count: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    detail: (@Composable () -> Unit)? = null,
) {
    ActionListItem(
        onClick = onClick,
        leading = { Octicon(icon, null, tint = PrimerTheme.colors.foreground.muted) },
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                trailing?.invoke()
                Octicon(Octicons.ChevronRight16, null, tint = PrimerTheme.colors.foreground.muted)
            }
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.SemiBold)
            if (count != null) CounterLabel(count)
        }
        detail?.invoke()
    }
}

@Composable
private fun Releases(repo: RepoId, details: RepoDetailsQuery.Repository) {
    val navigator = LocalNavigator.current
    val total = details.releases.totalCount
    if (total == 0) {
        AboutRow("Create a new release", Octicons.Tag16, { navigator.navigate(Route.EditRelease(repo)) })
        return
    }
    val latest = details.latestRelease
    AboutRow("Releases", Octicons.Tag16, { navigator.navigate(Route.Releases(repo)) }, count = formatNumber(total)) {
        if (latest != null) {
            Row(
                Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    latest.name?.ifBlank { null } ?: latest.tagName,
                    Modifier.weight(1f, fill = false),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Label("Latest", variant = LabelVariant.Success)
                latest.publishedAt?.let {
                    Text(
                        it.relativeTime(),
                        style = PrimerTheme.typography.caption,
                        color = PrimerTheme.colors.foreground.muted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun Packages(repo: RepoId, total: Int) {
    val navigator = LocalNavigator.current
    AboutRow("Packages", Octicons.Package16, { navigator.navigate(Route.Packages(repo.owner, repo.name)) }, count = "$total")
}

@Composable
private fun Deployments(repo: RepoId, details: RepoDetailsQuery.Repository) {
    val navigator = LocalNavigator.current
    val environments = details.environments.nodes.orEmpty().filterNotNull().filter { it.latestCompletedDeployment != null }
        .sortedByDescending { it.latestCompletedDeployment?.createdAt }.take(MAX_ENVIRONMENTS)
    AboutRow(
        "Deployments",
        Octicons.Rocket16,
        { navigator.navigate(Route.Deployments(repo)) },
        count = formatNumber(details.deployments.totalCount),
    ) {
        environments.forEach { environment ->
            val deployment = environment.latestCompletedDeployment ?: return@forEach
            val colors = PrimerTheme.colors.foreground
            Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                when (deployment.state) {
                    DeploymentState.ACTIVE, DeploymentState.SUCCESS -> Octicon(
                        Octicons.CheckCircleFill16, "Active", tint = colors.success, size = 14.dp,
                    )
                    DeploymentState.ERROR, DeploymentState.FAILURE -> Octicon(
                        Octicons.XCircleFill16, "Failed", tint = colors.danger, size = 14.dp,
                    )
                    else -> Octicon(Octicons.DotFill16, "Inactive", tint = colors.muted, size = 14.dp)
                }
                Text(environment.name, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(deployment.createdAt.relativeTime(), style = PrimerTheme.typography.caption, color = colors.muted, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Contributors(repo: RepoId, contributors: List<Contributor>) {
    val navigator = LocalNavigator.current
    val count = if (contributors.size < RepoModel.MAX_CONTRIBUTORS) "${contributors.size}" else "${RepoModel.MAX_CONTRIBUTORS}+"
    AboutRow(
        "Contributors", Octicons.People16, { navigator.navigate(Route.Contributors(repo)) }, count = count,
        trailing = { AvatarStack(contributors.map { it.avatarUrl }, size = 24.dp, max = 5) },
    )
}

@Composable
private fun Properties(properties: List<RepoDetailsQuery.Node2>) {
    ActionListItem(
        leading = { Octicon(Octicons.Note16, null, tint = PrimerTheme.colors.foreground.muted) },
        verticalAlignment = Alignment.Top,
    ) {
        Text("Custom properties", fontWeight = FontWeight.SemiBold)
        properties.forEach { property ->
            val value = property.value.let { if (it is List<*>) it.joinToString(", ") else it.toString() }
            Text("${property.propertyName}: $value", style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
        }
    }
}

@Composable
private fun Languages(repo: RepoId, languages: List<LanguageShare>) {
    val navigator = LocalNavigator.current
    val other = PrimerTheme.colors.foreground.muted
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
        ProgressBar(languages.map { ProgressSegment(it.fraction, parseHexColor(it.color) ?: other) })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            languages.forEach { language ->
                val search = { navigator.navigate(Route.Search("repo:$repo language:\"${language.name}\"", SearchType.Code)) }
                Row(
                    Modifier.clip(PrimerShape).clickable(enabled = language.name != "Other", onClick = search).heightIn(min = 30.dp),
                    Arrangement.spacedBy(6.dp),
                    Alignment.CenterVertically,
                ) {
                    LanguageDot(language.name, language.color)
                    Text(language.percent, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
                }
            }
        }
    }
}
