package io.github.kuucheen.bettergithub.feature.releases.deployments

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private const val COLLAPSED_ENVIRONMENTS = 4

@Composable
fun DeploymentsScreen(repo: RepoId, model: DeploymentsModel = koinViewModel(key = "deployments:$repo") { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    val environments by model.environments.state.collectAsStateWithLifecycle()
    val selected by model.environment.collectAsStateWithLifecycle()
    var opened by remember { mutableStateOf<DeploymentInfo?>(null) }
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar("Deployments", subtitle = "$repo", onBack = navigator::back)
        PagedList(
            model.deployments,
            key = DeploymentInfo::id,
            header = {
                val known = environments.valueOrNull.orEmpty()
                if (known.isNotEmpty()) item(key = "environments") { Environments(known, selected, model::show) }
                item(key = "history") { SectionHeader(if (selected == null) "Latest deployments" else "Deployments to $selected") }
            },
            empty = { Blankslate("There aren't any deployments", icon = Octicons.Rocket24) },
        ) { deployment -> DeploymentRow(deployment) { opened = deployment } }
    }
    opened?.let { deployment -> DeploymentSheet(repo, deployment, model) { opened = null } }
}

@Composable
private fun Environments(environments: List<EnvironmentInfo>, selected: String?, onSelect: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val visible = if (expanded || environments.size <= COLLAPSED_ENVIRONMENTS + 1) environments else environments.take(
        COLLAPSED_ENVIRONMENTS,
    )
    BorderBox(Modifier.padding(16.dp)) {
        ActionListItem("All environments", icon = Octicons.Rocket16, selected = selected == null, onClick = { onSelect(null) })
        visible.forEach { environment ->
            Divider()
            EnvironmentRow(environment, environment.name == selected) { onSelect(environment.name) }
        }
        if (visible.size < environments.size) {
            Divider()
            ActionListItem(
                "Show ${environments.size - visible.size} more environments", icon = Octicons.ChevronDown16, onClick = { expanded = true },
            )
        }
    }
}

@Composable
private fun EnvironmentRow(environment: EnvironmentInfo, isSelected: Boolean, onClick: () -> Unit) {
    val navigator = LocalNavigator.current
    ActionListItem(
        onClick = onClick,
        selected = isSelected,
        leading = { StateIcon(environment.state ?: DeployState.Inactive) },
        trailing = environment.url?.let { url ->
            { IconButton(Octicons.LinkExternal16, "Open ${environment.name}", { navigator.openUrl(url) }, iconSize = 16.dp) }
        },
    ) {
        Text(environment.name, style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            environment.date?.let { "Last deployed ${it.relativeTime()}" } ?: "No deployments",
            style = PrimerTheme.typography.caption,
            color = PrimerTheme.colors.foreground.muted,
        )
    }
}

@Composable
private fun DeploymentRow(deployment: DeploymentInfo, onClick: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(onClick = onClick, leading = { StateIcon(deployment.state) }, verticalAlignment = Alignment.Top) {
        Text(deployment.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = PrimerTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                deployment.environment,
                Modifier.weight(1f, fill = false),
                style = PrimerTheme.typography.bodySmall,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (deployment.state == DeployState.Active) Label("Active", variant = LabelVariant.Success)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(deployment.creator.avatarUrl, null, size = 16.dp)
            val facts = listOfNotNull(
                deployment.creator.login, deployment.branch ?: deployment.commit.take(7), deployment.date.relativeTime(),
            )
            Text(
                facts.joinToString(" · "),
                style = PrimerTheme.typography.caption,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DeploymentSheet(repo: RepoId, deployment: DeploymentInfo, model: DeploymentsModel, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    val loader = model.history(deployment.id)
    val history by loader.state.collectAsStateWithLifecycle()
    BottomSheet(onDismiss, title = deployment.environment) {
        deployment.url?.let { url ->
            ActionListItem(
                "View deployment",
                icon = Octicons.LinkExternal16,
                description = url.substringAfter("://"),
                onClick = { navigator.openUrl(url) },
            )
        }
        deployment.logUrl?.let { url -> ActionListItem("View logs", icon = Octicons.Log16, onClick = { navigator.openUrl(url) }) }
        ActionListItem(
            "View commit", icon = Octicons.GitCommit16, description = deployment.commit.take(7),
            onClick = { navigator.navigate(Route.Commit(repo, deployment.commit)) },
        )
        Divider()
        SectionHeader("History")
        when (val state = history) {
            LoadState.Loading -> SkeletonList(rows = 3, avatar = false)
            is LoadState.Failed -> ErrorState(state.error, loader::refresh)
            is LoadState.Loaded -> state.value.forEach { step ->
                ActionListItem(leading = { StateIcon(step.state) }, onClick = step.logUrl?.let { url -> { navigator.openUrl(url) } }) {
                    Text(step.state.title, style = PrimerTheme.typography.titleSmall)
                    step.description?.let { Text(it, style = PrimerTheme.typography.bodySmall) }
                    Text(
                        "${step.creator.orEmpty()} · ${step.date.relativeTime()}",
                        style = PrimerTheme.typography.caption,
                        color = PrimerTheme.colors.foreground.muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun StateIcon(state: DeployState) {
    val (icon, color) = state.icon()
    Octicon(icon, state.title, tint = color)
}

@Composable
private fun DeployState.icon(): Pair<ImageVector, Color> {
    val colors = PrimerTheme.colors.foreground
    return when (this) {
        DeployState.Active, DeployState.Success -> Octicons.CheckCircleFill16 to colors.success
        DeployState.Failure -> Octicons.XCircleFill16 to colors.danger
        DeployState.InProgress -> Octicons.DotFill16 to colors.attention
        DeployState.Waiting -> Octicons.Clock16 to colors.attention
        DeployState.Inactive -> Octicons.CheckCircle16 to colors.muted
    }
}
