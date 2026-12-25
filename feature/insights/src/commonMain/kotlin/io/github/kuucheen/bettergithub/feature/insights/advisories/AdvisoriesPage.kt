package io.github.kuucheen.bettergithub.feature.insights.advisories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.feature.insights.shared.RepoPage
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

internal class AdvisoriesModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    private val _state = MutableStateFlow(AdvisoryState.Published)
    val state: StateFlow<AdvisoryState> = _state.asStateFlow()

    val advisories: Pager<Advisory> = pager(Advisory::ghsaId) { cursor ->
        github.getPage<Advisory>("/repos/$repo/security-advisories", cursor, "state" to state.value.name.lowercase())
    }

    fun show(state: AdvisoryState) {
        if (state == _state.value) return
        _state.value = state
        advisories.refresh(clear = true)
    }
}

private val TABS = listOf(AdvisoryState.Published, AdvisoryState.Triage, AdvisoryState.Draft, AdvisoryState.Closed)

/** The advisories of the repository. Those that aren't published are only offered to its administrators. */
@Composable
internal fun AdvisoriesPage(
    repo: RepoId,
    onBack: () -> Unit,
    onDraft: () -> Unit,
    model: AdvisoriesModel = koinViewModel(key = "advisories:$repo") { parametersOf(repo) },
) {
    val navigator = LocalNavigator.current
    val state by model.state.collectAsStateWithLifecycle()
    val canAdminister = rememberRepoHeader(repo)?.canAdminister == true
    ShowMessages(model)
    RepoPage(
        repo,
        "Security advisories",
        "security/advisories",
        onBack,
        actions = { if (canAdminister) IconButton(Octicons.Plus24, "New draft advisory", onDraft) },
    ) {
        Column {
            if (canAdminister) UnderlineNav(TABS.map { NavTab(it.title) }, TABS.indexOf(state), { model.show(TABS[it]) })
            PagedList(
                model.advisories, Advisory::ghsaId,
                empty = {
                    Blankslate(
                        if (state == AdvisoryState.Published) "No published advisories" else "Nothing here",
                        description = "Advisories tell people about vulnerabilities that were found and fixed."
                            .takeIf { state == AdvisoryState.Published },
                        icon = Octicons.ShieldCheck24,
                    )
                },
            ) { advisory -> AdvisoryRow(advisory) { navigator.navigate(Route.Advisory(repo, advisory.ghsaId)) } }
        }
    }
}

@Composable
private fun AdvisoryRow(advisory: Advisory, onClick: () -> Unit) {
    val (icon, color) = advisory.state.icon()
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(onClick = onClick, leading = { Octicon(icon, advisory.state.title, tint = color) }, verticalAlignment = Alignment.Top) {
        Text(advisory.summary, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
        val (person, time) = advisory.origin
        val verb = if (advisory.publishedAt != null) "published" else "opened"
        Text(
            "${advisory.ghsaId} $verb ${time?.relativeTime().orEmpty()}${person?.let { " by ${it.login}" }.orEmpty()}",
            style = PrimerTheme.typography.caption, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        FlowRow(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp)) { advisory.severity?.let { SeverityLabel(it) } }
    }
}

@Composable
internal fun AdvisoryState.icon(): Pair<ImageVector, Color> {
    val colors = PrimerTheme.colors.foreground
    return when (this) {
        AdvisoryState.Published -> Octicons.Shield16 to colors.success
        AdvisoryState.Triage -> Octicons.Shield16 to colors.attention
        AdvisoryState.Draft -> Octicons.Shield16 to colors.muted
        AdvisoryState.Closed, AdvisoryState.Withdrawn -> Octicons.ShieldX16 to colors.danger
    }
}
