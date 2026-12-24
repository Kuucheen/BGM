package io.github.kuucheen.bettergithub.feature.repo.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonBox
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoOverviewQuery

@Composable
internal fun DocumentTabs(documents: List<RepoDocument>, selected: RepoDocument, onSelect: (RepoDocument) -> Unit) {
    UnderlineNav(
        tabs = documents.map { NavTab(it.title, it.icon) },
        selectedIndex = documents.indexOf(selected),
        onSelect = { onSelect(documents[it]) },
        background = PrimerTheme.colors.background.default,
    )
}

@Composable
internal fun DocumentContent(repository: RepoOverviewQuery.Repository, document: RepoDocument, ref: RepoRef?, model: RepoModel, canWrite: Boolean) {
    val loader = model.document(document, ref)
    val state by loader.state.collectAsStateWithLifecycle()
    when (val current = state) {
        LoadState.Loading -> DocumentPlaceholder()
        is LoadState.Failed -> ErrorState(current.error, loader::refresh)
        is LoadState.Loaded -> {
            val content = current.value
            if (content == null) {
                MissingReadme(repository, canWrite)
            } else {
                GitHubHtml(
                    html = content.html,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    repo = document.repo,
                    ref = ref?.name.takeIf { document.followsRef },
                    path = content.folder,
                )
            }
        }
    }
}

@Composable
private fun MissingReadme(repository: RepoOverviewQuery.Repository, canWrite: Boolean) {
    val navigator = LocalNavigator.current
    if (!canWrite) {
        Blankslate("No README", icon = Octicons.Book24)
        return
    }
    Blankslate("Add a README", description = "Help people interested in this repository understand your project.", icon = Octicons.Book24) {
        Button(
            "Add a README",
            { navigator.navigate(Route.EditFile(repository.id(), ref = null, path = "README.md", isNew = true)) },
            variant = ButtonVariant.Primary,
        )
    }
}

@Composable
private fun DocumentPlaceholder() {
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        SkeletonBox(Modifier.fillMaxWidth(0.5f).height(24.dp))
        listOf(1f, 0.95f, 0.8f, 1f, 0.9f, 0.4f).forEach { SkeletonBox(Modifier.fillMaxWidth(it).height(14.dp)) }
    }
}
