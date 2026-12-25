package io.github.kuucheen.bettergithub.feature.insights.project

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.ProgressBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The checklist of files that help others to contribute. */
@Composable
internal fun CommunityPage(repo: RepoId, model: CommunityModel = koinViewModel(key = "community:$repo") { parametersOf(repo) }) {
    val canWrite = rememberRepoHeader(repo)?.canWrite == true
    ShowMessages(model)
    LoadContent(model.community) { community ->
        LazyColumn(Modifier.fillMaxSize()) {
            item(key = "progress") { Progress(repo, community) }
            items(community.standards, key = { it.title }) { StandardRow(repo, it, community.branch, canWrite) }
        }
    }
}

@Composable
private fun Progress(repo: RepoId, community: Community) {
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp)) {
        Text("Checklist", style = PrimerTheme.typography.titleMedium)
        Text(
            "Here's how ${repo.name} compares to the recommended community standards.",
            color = PrimerTheme.colors.foreground.muted,
        )
        ProgressBar(community.percentage / 100f, Modifier.fillMaxWidth().padding(top = 8.dp))
        Text("${community.percentage}% complete", style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
    }
    Divider()
}

@Composable
private fun StandardRow(repo: RepoId, standard: CommunityStandard, branch: String?, canWrite: Boolean) {
    val navigator = LocalNavigator.current
    val colors = PrimerTheme.colors.foreground
    val file = standard.suggestedFile
    ActionListItem(
        onClick = standard.url?.let { url -> { navigator.openUrl(url) } },
        leading = {
            if (standard.isDone) {
                Octicon(Octicons.Check16, "Done", tint = colors.success)
            } else {
                Octicon(Octicons.DotFill16, "Missing", tint = colors.attention)
            }
        },
        trailing = {
            when {
                standard.url != null -> Octicon(Octicons.ChevronRight16, null, tint = colors.muted)
                !standard.isDone && canWrite && file != null && branch != null ->
                    Button("Add", { navigator.navigate(Route.EditFile(repo, branch, file, isNew = true)) }, size = ButtonSize.Small)
            }
        },
    ) {
        Text(standard.title)
        if (standard.detail != null) {
            Text(
                standard.detail,
                style = PrimerTheme.typography.caption,
                color = colors.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    Divider()
}
