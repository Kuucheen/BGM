package io.github.kuucheen.bettergithub.feature.actions.caches

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatBytes
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.ProgressBar
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.actions.api.Cache
import io.github.kuucheen.bettergithub.feature.actions.api.CacheOrder
import io.github.kuucheen.bettergithub.feature.actions.details.MutedCaption
import io.github.kuucheen.bettergithub.feature.actions.shared.BranchPanel
import io.github.kuucheen.bettergithub.feature.actions.shared.rememberCopy
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun CachesScreen(repo: RepoId, model: CachesModel = koinViewModel(key = "caches:$repo") { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    val header = rememberRepoHeader(repo)
    val filter by model.filter.collectAsStateWithLifecycle()
    var opened by remember { mutableStateOf<Cache?>(null) }
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar(title = "Caches", subtitle = "$repo", onBack = navigator::back)
        PagedList(
            model.caches,
            key = Cache::id,
            header = {
                item(key = "usage") { Usage(model) }
                item(key = "filters") { CacheFilters(filter, header?.defaultBranch, model) }
            },
            placeholder = { SkeletonList(avatar = false) },
            empty = {
                if (filter.isActive) {
                    Blankslate("No caches matched your search", icon = Octicons.Search24) {
                        Button("Clear filters", { model.show(CacheFilter(filter.order)) })
                    }
                } else {
                    Blankslate(
                        "No caches yet",
                        description = "Workflows can store dependencies and other files here to run faster next time.",
                        icon = Octicons.Database24,
                    )
                }
            },
        ) { cache -> CacheRow(cache) { opened = cache } }
    }
    opened?.let { CacheSheet(repo, it, mayDelete = header?.canWrite == true, model, onDismiss = { opened = null }) }
}

@Composable
private fun Usage(model: CachesModel) {
    val usage by model.usage.state.collectAsStateWithLifecycle()
    val limit by model.limit.state.collectAsStateWithLifecycle()
    if (usage is LoadState.Failed) return
    val loaded = usage.valueOrNull
    val limitBytes = limit.valueOrNull?.let { it.toLong() shl 30 }
    Column(Modifier.padding(horizontal = 16.dp).padding(top = 16.dp), Arrangement.spacedBy(8.dp)) {
        Text(
            loaded?.let {
                val size = listOfNotNull(it.activeCachesSizeInBytes, limitBytes).joinToString(" of ", transform = ::formatBytes)
                "$size used by ${plural(it.activeCachesCount, "cache")}"
            } ?: "Loading usage",
            style = PrimerTheme.typography.titleMedium,
        )
        if (loaded != null && limitBytes != null) {
            val fraction = loaded.activeCachesSizeInBytes.toFloat() / limitBytes
            val background = PrimerTheme.colors.background
            ProgressBar(fraction, color = if (fraction > 0.9f) background.attentionEmphasis else background.successEmphasis)
        }
        MutedCaption("GitHub deletes caches that nobody used for 7 days, and the oldest ones when there are too many.")
    }
}

@Composable
private fun CacheFilters(filter: CacheFilter, defaultBranch: String?, model: CachesModel) {
    var choosingBranch by remember { mutableStateOf(false) }
    Column {
        SearchInput(filter.key, model::search, Modifier.padding(horizontal = 16.dp).padding(top = 16.dp), "Search by the start of the key")
        FilterBar {
            val orders = CacheOrder.entries.map { order ->
                MenuItem(order.title, selected = order == filter.order) { model.show(filter.copy(order = order)) }
            }
            ActionMenu(orders) { open -> FilterChip(filter.order.title, false, open, icon = Octicons.SortDesc16) }
            FilterChip(filter.branch ?: "Branch", filter.branch != null, { choosingBranch = true }, icon = Octicons.GitBranch16)
            if (filter.isActive) {
                FilterChip("Clear", false, { model.show(CacheFilter(filter.order)) }, icon = Octicons.X16, dropdown = false)
            }
        }
        Divider()
    }
    if (choosingBranch) {
        BranchPanel(
            model.branches,
            filter.branch,
            onSelect = { model.show(filter.copy(branch = it)) },
            onDismiss = { choosingBranch = false },
            first = defaultBranch,
        )
    }
}

@Composable
private fun CacheRow(cache: Cache, onClick: () -> Unit) {
    ActionListItem(onClick = onClick) {
        Text(cache.key, style = PrimerTheme.typography.codeInline, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(formatBytes(cache.sizeInBytes), style = PrimerTheme.typography.caption, maxLines = 1)
            Text(
                cache.refName,
                Modifier.weight(1f, fill = false),
                style = PrimerTheme.typography.caption,
                color = PrimerTheme.colors.foreground.muted,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            cache.lastAccessedAt?.let { MutedCaption("used ${it.relativeTime()}") }
        }
    }
}

@Composable
private fun CacheSheet(repo: RepoId, cache: Cache, mayDelete: Boolean, model: CachesModel, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    var asksDelete by remember { mutableStateOf(false) }
    fun close(action: () -> Unit) {
        onDismiss()
        action()
    }
    BottomSheet(onDismiss, title = "Cache") {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
            SelectionContainer { Text(cache.key, style = PrimerTheme.typography.codeBlock) }
            val created = cache.createdAt?.let { "created ${it.relativeTime()}" }
            val used = cache.lastAccessedAt?.let { "last used ${it.relativeTime()}" }
            MutedCaption(listOfNotNull(formatBytes(cache.sizeInBytes), created, used).joinToString(" · "))
        }
        Divider()
        ActionListItem("Copy key", icon = Octicons.Copy16, onClick = { close { copy(cache.key) } })
        val pull = cache.pullNumber
        if (pull != null) {
            ActionListItem("View pull request", description = "#$pull", icon = Octicons.GitPullRequest16, onClick = {
                close { navigator.navigate(Route.Pull(repo, pull)) }
            })
        } else if (cache.isOfBranch) {
            ActionListItem("Show only this branch", description = cache.refName, icon = Octicons.GitBranch16, onClick = {
                close { model.show(model.filter.value.copy(branch = cache.refName)) }
            })
        }
        if (mayDelete) ActionListItem("Delete cache", icon = Octicons.Trash16, danger = true, onClick = { asksDelete = true })
    }
    if (asksDelete) {
        ConfirmDialog(
            "Delete this cache?",
            "The next workflow run that needs it has to create it again.",
            "Delete cache",
            onConfirm = { close { model.delete(cache) } },
            onDismiss = { asksDelete = false },
            danger = true,
        )
    }
}
