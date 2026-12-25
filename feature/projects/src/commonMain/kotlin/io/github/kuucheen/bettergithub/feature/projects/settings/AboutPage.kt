package io.github.kuucheen.bettergithub.feature.projects.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.feature.projects.model.Project
import io.github.kuucheen.bettergithub.feature.projects.model.status
import io.github.kuucheen.bettergithub.feature.projects.shared.ProjectStatusLabel
import kotlinx.datetime.number
import org.koin.compose.koinInject

/** Description, README and linked repositories, like the side panel of a project on github.com. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AboutPage(project: Project, onUpdates: () -> Unit, onClose: () -> Unit) {
    val navigator = LocalNavigator.current
    val summary = project.summary
    Column(Modifier.fillMaxSize()) {
        TopBar(summary.title, subtitle = "${summary.owner.login} #${summary.number}", onBack = onClose)
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Label(if (summary.isPublic) "Public" else "Private")
                    if (summary.isClosed) Label("Closed", variant = LabelVariant.Done)
                    if (summary.isTemplate) Label("Template")
                }
                Text(
                    summary.description ?: "No description provided.",
                    color = if (summary.description == null) PrimerTheme.colors.foreground.muted else PrimerTheme.colors.foreground.default,
                )
                Text(
                    "Updated ${summary.updatedAt.relativeTime()}",
                    style = PrimerTheme.typography.caption,
                    color = PrimerTheme.colors.foreground.muted,
                )
            }
            Divider()
            ActionListItem(
                onClick = onUpdates, trailing = { Octicon(Octicons.ChevronRight16, null, tint = PrimerTheme.colors.foreground.muted) },
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Status updates")
                    summary.status?.let { ProjectStatusLabel(it) }
                }
            }
            Divider()
            if (project.readme.isNotBlank()) {
                SectionHeader("README")
                Markdown(project.readme, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            if (project.repositories.isNotEmpty()) {
                SectionHeader("Repositories", count = project.repositories.size)
                project.repositories.forEach { repo ->
                    ActionListItem("${repo.repo}", icon = Octicons.Repo16, onClick = { navigator.navigate(Route.Repo(repo.repo)) })
                }
            }
        }
    }
}

/** GitHub only returns the source of a README, so it is rendered separately. */
@Composable
private fun Markdown(source: String, modifier: Modifier) {
    val github = koinInject<GitHubClient>()
    val html by produceState<String?>(null, source) {
        value = try {
            github.renderMarkdown(source)
        } catch (_: GitHubException) {
            ""
        }
    }
    val rendered = html
    when {
        rendered == null -> Spinner(modifier, 24.dp)
        rendered.isEmpty() -> Text(source, modifier)
        else -> GitHubHtml(rendered, modifier.fillMaxWidth())
    }
}
