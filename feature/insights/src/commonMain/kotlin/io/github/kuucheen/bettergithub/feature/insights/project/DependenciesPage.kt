package io.github.kuucheen.bettergithub.feature.insights.project

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import kotlinx.coroutines.flow.map
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

internal class DependenciesModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    val dependencies: Loader<List<Dependency>> = loader {
        github.cachedGet<SbomResponse>("/repos/$repo/dependency-graph/sbom").map { Cached(it.value.sbom.toDependencies(), it.isFresh) }
    }
}

/** Everything the repository is built with, from its dependency graph. */
@Composable
internal fun DependenciesPage(repo: RepoId, model: DependenciesModel = koinViewModel(key = "dependencies:$repo") { parametersOf(repo) }) {
    ShowMessages(model)
    LoadContent(model.dependencies) { dependencies ->
        if (dependencies.isEmpty()) {
            Blankslate(
                "No dependencies found",
                description = "GitHub finds them in manifests and lock files on the default branch.",
                icon = Octicons.Package24,
            )
        } else {
            Dependencies(dependencies)
        }
    }
}

@Composable
private fun Dependencies(all: List<Dependency>) {
    val navigator = LocalNavigator.current
    var query by rememberSaveable { mutableStateOf("") }
    var ecosystem by rememberSaveable { mutableStateOf<Ecosystem?>(null) }
    var onlyDirect by rememberSaveable { mutableStateOf(false) }
    val shown = remember(all, query, ecosystem, onlyDirect) {
        all.filter {
            it.name.contains(query.trim(), ignoreCase = true) &&
                (ecosystem == null || it.ecosystem == ecosystem) &&
                (!onlyDirect || it.isDirect)
        }
    }
    Column {
        SearchInput(
            query, { query = it }, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), placeholder = "Search all dependencies",
        )
        FilterBar {
            val ecosystems = remember(all) { all.mapNotNull { it.ecosystem }.distinct().sorted() }
            if (ecosystems.size > 1) {
                val choices = listOf(MenuItem("All ecosystems", selected = ecosystem == null) { ecosystem = null }) +
                    ecosystems.map { MenuItem(it.title, selected = it == ecosystem) { ecosystem = it } }
                ActionMenu(choices) { open -> FilterChip(ecosystem?.title ?: "Ecosystem", ecosystem != null, open) }
            }
            if (all.any { it.isDirect } && all.any { !it.isDirect }) {
                FilterChip("Direct", onlyDirect, { onlyDirect = !onlyDirect }, dropdown = false)
            }
        }
        Text(
            plural(shown.size, "dependency", "dependencies"),
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = PrimerTheme.typography.caption,
            color = PrimerTheme.colors.foreground.muted,
        )
        Divider()
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.id }) { dependency ->
                DependencyRow(dependency) { dependency.url?.let(navigator::openUrl) }
                Divider()
            }
            if (shown.isEmpty()) item(key = "empty") { Blankslate("No dependencies match", icon = Octicons.Search24) }
        }
    }
}

@Composable
private fun DependencyRow(dependency: Dependency, onClick: () -> Unit) {
    ActionListItem(
        onClick = onClick,
        enabled = dependency.url != null,
        trailing = { if (dependency.isDirect) Label("Direct", variant = LabelVariant.Muted) },
    ) {
        Text(dependency.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val details = listOfNotNull(dependency.version?.let(::shortVersion), dependency.ecosystem?.title, dependency.license)
        Text(
            details.joinToString(" · "),
            style = PrimerTheme.typography.caption,
            color = PrimerTheme.colors.foreground.muted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val COMMIT = Regex("[0-9a-f]{40}")

/** Actions are often pinned to a commit instead of a version. */
private fun shortVersion(version: String): String = if (COMMIT.matches(version)) version.take(7) else version
