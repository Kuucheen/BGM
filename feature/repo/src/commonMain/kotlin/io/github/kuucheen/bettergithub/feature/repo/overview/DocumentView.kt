package io.github.kuucheen.bettergithub.feature.repo.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonBox
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.HtmlDocument
import io.github.kuucheen.bettergithub.core.markup.HtmlHeading
import io.github.kuucheen.bettergithub.core.markup.gitHubHtml
import io.github.kuucheen.bettergithub.core.markup.rememberHtmlDocument
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoOverviewQuery

/** The document below the tabs. [html] stays null until it is prepared for drawing. */
internal class ShownDocument(val loader: Loader<RenderedDocument?>, val state: LoadState<RenderedDocument?>, val html: HtmlDocument?)

@Composable
internal fun rememberShownDocument(document: RepoDocument, ref: RepoRef?, model: RepoModel): ShownDocument {
    val loader = model.document(document, ref)
    val state by loader.state.collectAsStateWithLifecycle()
    val html = state.valueOrNull?.let { rememberHtmlDocument(it.html, document.repo, ref?.name.takeIf { document.followsRef }, it.folder) }
    return ShownDocument(loader, state, html)
}

@Composable
internal fun DocumentTabs(
    documents: List<RepoDocument>,
    selected: RepoDocument,
    onSelect: (RepoDocument) -> Unit,
    headings: List<HtmlHeading>,
    onOpenHeading: (position: Int) -> Unit,
) {
    var showsOutline by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().padding(bottom = 16.dp), Alignment.BottomStart) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            UnderlineNav(
                tabs = documents.map { NavTab(it.title, it.icon) },
                selectedIndex = documents.indexOf(selected),
                onSelect = { onSelect(documents[it]) },
                modifier = Modifier.weight(1f),
                background = PrimerTheme.colors.background.default,
            )
            if (headings.size > 1) IconButton(Octicons.ListUnordered16, "Outline", { showsOutline = true }, iconSize = 16.dp)
        }
        // Continues the line of the tabs below the button.
        Divider(color = PrimerTheme.colors.border.default)
    }
    if (showsOutline) {
        Outline(headings, onDismiss = { showsOutline = false }) {
            showsOutline = false
            onOpenHeading(it.position)
        }
    }
}

@Composable
private fun Outline(headings: List<HtmlHeading>, onDismiss: () -> Unit, onSelect: (HtmlHeading) -> Unit) {
    val top = headings.minOf { it.level }
    BottomSheet(onDismiss, title = "Outline") {
        headings.forEach { heading ->
            ActionListItem(onClick = { onSelect(heading) }) {
                Text(
                    heading.text,
                    Modifier.padding(start = 16.dp * (heading.level - top)),
                    fontWeight = if (heading.level == top) FontWeight.SemiBold else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

internal fun LazyListScope.document(
    document: ShownDocument,
    repository: RepoOverviewQuery.Repository,
    ref: RepoRef?,
    canWrite: Boolean,
    onOpenHeading: (position: Int) -> Unit,
) {
    val state = document.state
    when {
        state is LoadState.Failed -> item { ErrorState(state.error, document.loader::refresh) }
        state is LoadState.Loaded && state.value == null -> item { MissingReadme(repository, ref, canWrite) }
        document.html == null -> item { DocumentPlaceholder() }
        else -> gitHubHtml(document.html, onAnchorClick = onOpenHeading)
    }
}

@Composable
private fun MissingReadme(repository: RepoOverviewQuery.Repository, ref: RepoRef?, canWrite: Boolean) {
    val navigator = LocalNavigator.current
    if (!canWrite) {
        Blankslate("No README", icon = Octicons.Book24)
        return
    }
    Blankslate("Add a README", description = "Help people interested in this repository understand your project.", icon = Octicons.Book24) {
        Button(
            "Add a README",
            { navigator.navigate(Route.EditFile(repository.id(), ref?.name, path = "README.md", isNew = true)) },
            variant = ButtonVariant.Primary,
        )
    }
}

@Composable
private fun DocumentPlaceholder() {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
        SkeletonBox(Modifier.fillMaxWidth(0.5f).height(24.dp))
        listOf(1f, 0.95f, 0.8f, 1f, 0.9f, 0.4f).forEach { SkeletonBox(Modifier.fillMaxWidth(it).height(14.dp)) }
    }
}
