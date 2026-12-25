package io.github.kuucheen.bettergithub.feature.releases.packages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.releases.ReleaseChanges
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private const val PER_TYPE = 100
private const val MOST_PER_TYPE = 1_000

/** The packages of an account, or only those that belong to its repository [repo]. */
class PackagesModel(
    private val login: String,
    private val repo: String?,
    private val github: GitHubClient,
    changes: ReleaseChanges,
) : ScreenModel() {
    /** GitHub only lists one type at a time. */
    val packages: Loader<List<PackageInfo>> = freshLoader {
        val owner = github.packageOwner(login)
        coroutineScope {
            PackageType.entries.map { type ->
                async { github.allPackages(owner, type) }
            }.awaitAll()
            // Docker images that moved to the container registry are listed as both.
        }.flatten().distinctBy { it.id }.filter { repo == null || it.repository?.name.equals(repo, ignoreCase = true) }.sortedByDescending { it.updatedAt }
    }

    init {
        changes.of(login).onEach { packages.refresh() }.launchIn(viewModelScope)
    }

    private suspend fun GitHubClient.allPackages(owner: PackageOwner, type: PackageType): List<PackageInfo> {
        val found = mutableListOf<PackageInfo>()
        var cursor: String? = null
        do {
            val page = getPage<PackageInfo>("${owner.path}/packages", cursor, "package_type" to type.key, perPage = PER_TYPE)
            found += page.items
            cursor = page.nextCursor
        } while (cursor != null && found.size < MOST_PER_TYPE)
        return found
    }
}

@Composable
fun PackagesScreen(login: String, repo: String?) {
    val model = koinViewModel<PackagesModel>(key = "packages:$login/$repo") { parametersOf(login, repo) }
    val navigator = LocalNavigator.current
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar("Packages", subtitle = if (repo == null) login else "$login/$repo", onBack = navigator::back)
        LoadContent(model.packages) { packages -> PackageList(login, packages) }
    }
}

@Composable
private fun PackageList(login: String, packages: List<PackageInfo>) {
    var query by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf<PackageType?>(null) }
    val types = PackageType.entries.filter { type -> packages.any { it.packageType == type } }
    val visible = packages.filter { (type == null || it.packageType == type) && it.name.contains(query.trim(), ignoreCase = true) }
    LazyColumn(Modifier.fillMaxSize()) {
        if (packages.isNotEmpty()) {
            item(key = "search") {
                SearchInput(
                    query, { query = it }, Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp), placeholder = "Search packages…",
                )
            }
        }
        if (types.size > 1) {
            item(key = "types") {
                FilterBar {
                    types.forEach { choice ->
                        FilterChip(
                            choice.title, type == choice, { type = choice.takeIf { type != choice } }, icon = choice.icon, dropdown = false,
                        )
                    }
                }
            }
        }
        items(visible, key = { it.id }) { item ->
            PackageRow(login, item)
            Divider()
        }
        if (visible.isEmpty()) {
            item(key = "empty") {
                Blankslate(
                    if (packages.isEmpty()) "No packages published" else "No packages match your search",
                    description = if (packages.isEmpty()) "Packages published to GitHub's registries appear here." else null,
                    icon = Octicons.Package24,
                )
            }
        }
    }
}

@Composable
private fun PackageRow(login: String, item: PackageInfo) {
    val navigator = LocalNavigator.current
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        onClick = { navigator.navigate(Route.Package(login, item.packageType.key, item.name)) },
        leading = { Octicon(item.packageType.icon, item.packageType.title, tint = muted) },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                item.name,
                Modifier.weight(1f, fill = false),
                style = PrimerTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            if (item.visibility != "public") Label(item.visibility.replaceFirstChar { it.uppercase() }, variant = LabelVariant.Muted)
        }
        val facts = listOfNotNull(
            item.repository?.fullName, plural(item.versionCount, "version"), "updated ${item.updatedAt.relativeTime()}",
        )
        Text(
            facts.joinToString(" · "),
            style = PrimerTheme.typography.bodySmall,
            color = muted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal val PackageType.icon: ImageVector
    get() = when (this) {
        PackageType.Container, PackageType.Docker -> Octicons.Container16
        else -> Octicons.Package16
    }
