package io.github.kuucheen.bettergithub.feature.discussions.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.conversation.ActorUi
import io.github.kuucheen.bettergithub.core.conversation.LabelPicker
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.discussions.CategoryEmoji
import io.github.kuucheen.bettergithub.feature.discussions.CategoryUi

private enum class Panel { Category, Label, Author }

/** Buttons for the filters github.com has above discussions. Categories and labels only exist within a [repo]. */
@Composable
internal fun DiscussionFilterBar(
    repo: RepoId?,
    filters: DiscussionFilters,
    categories: List<CategoryUi>,
    knownAuthors: List<ActorUi>,
    onChange: (DiscussionFilters) -> Unit,
) {
    var panel by remember { mutableStateOf<Panel?>(null) }
    val category = categories.firstOrNull { it.slug == filters.category }
    FilterBar {
        if (!filters.isDefault) FilterChip("Clear", active = false, { onChange(filters.cleared()) }, icon = Octicons.X16, dropdown = false)
        if (repo != null) {
            FilterChip(category?.name ?: filters.category ?: "Category", active = filters.category != null, { panel = Panel.Category })
        }
        val statuses = DiscussionStatus.entries.map { status ->
            MenuItem(status.title, selected = status == filters.status) { onChange(filters.copy(status = status)) }
        }
        ActionMenu(statuses) { open ->
            FilterChip(filters.status.title, active = filters.status != DiscussionFilters.defaultStatus(filters.mine), open)
        }
        if (repo != null) {
            val labels = when (filters.labels.size) {
                0 -> "Label"
                1 -> "Label: ${filters.labels.first().name}"
                else -> "Label: ${filters.labels.first().name} +${filters.labels.size - 1}"
            }
            FilterChip(labels, active = filters.labels.isNotEmpty(), { panel = Panel.Label })
        }
        if (filters.mine != MyDiscussions.Created) {
            FilterChip(filters.author?.let { "Author: $it" } ?: "Author", active = filters.author != null, { panel = Panel.Author })
        }
    }
    val close = { panel = null }
    when (panel) {
        Panel.Category -> CategoryPanel("Filter by category", categories, category, close) { onChange(filters.copy(category = it?.slug)) }
        Panel.Label -> if (repo != null) LabelPicker(repo, filters.labels, { onChange(filters.copy(labels = it)) }, close)
        Panel.Author -> AuthorPanel(filters.author, knownAuthors, close) { onChange(filters.copy(author = it)) }
        null -> Unit
    }
}

/** Chooses one of the [categories]. Choosing the [selected] one again gives null. */
@Composable
internal fun CategoryPanel(
    title: String,
    categories: List<CategoryUi>,
    selected: CategoryUi?,
    onDismiss: () -> Unit,
    loading: Boolean = false,
    onApply: (CategoryUi?) -> Unit,
) = SelectPanel(
    title = title,
    items = categories,
    selected = setOfNotNull(selected),
    onApply = { chosen -> onApply(chosen.firstOrNull().takeIf { it != selected }) },
    onDismiss = onDismiss,
    searchText = { it.name },
    multiSelect = false,
    loading = loading,
) { category ->
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        CategoryEmoji(category.emoji, size = 22.dp)
        Column {
            Text(category.name, style = PrimerTheme.typography.titleSmall)
            if (category.description != null) {
                Text(
                    category.description,
                    style = PrimerTheme.typography.caption,
                    color = PrimerTheme.colors.foreground.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Everybody can start discussions, so any name can be used next to those that are [known] from the list. */
@Composable
private fun AuthorPanel(selected: String?, known: List<ActorUi>, onDismiss: () -> Unit, onApply: (String?) -> Unit) {
    var search by remember { mutableStateOf("") }
    val avatars = remember(known) { known.associate { it.login to it.avatarUrl } }
    SelectPanel(
        title = "Filter by author",
        items = remember(search, avatars, selected) { authorOptions(search, selected, avatars.keys) },
        selected = setOfNotNull(selected),
        onApply = { chosen -> onApply(chosen.firstOrNull().takeIf { it != selected }) },
        onDismiss = onDismiss,
        searchText = { it },
        multiSelect = false,
        placeholder = "Type a username",
        onSearch = { search = it },
    ) { login ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            avatars[login]?.let { Avatar(it, null, size = 24.dp) }
            Text(if (login == ME) "Me" else login, style = PrimerTheme.typography.titleSmall)
        }
    }
}

private const val ME = "@me"
private val LOGIN = Regex("[A-Za-z0-9][A-Za-z0-9-]*(\\[bot])?")

internal fun authorOptions(search: String, selected: String?, known: Collection<String>): List<String> {
    val typed = search.trim().removePrefix("@")
    val found = (listOfNotNull(ME, selected) + known).distinct().filter { it.contains(typed, ignoreCase = true) }
    return found + listOfNotNull(typed.takeIf { name -> LOGIN.matches(name) && found.none { it.equals(name, ignoreCase = true) } })
}

/** How many discussions there are, and their order. */
@Composable
internal fun DiscussionSortRow(filters: DiscussionFilters, count: Int?, onChange: (DiscussionFilters) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(
            when (count) {
                null -> ""
                1 -> "1 discussion"
                else -> "${formatNumber(count)} discussions"
            },
            Modifier.weight(1f),
            style = PrimerTheme.typography.titleSmall,
        )
        val sorts = DiscussionSort.entries.map { MenuItem(it.title, selected = it == filters.sort) { onChange(filters.copy(sort = it)) } }
        ActionMenu(sorts) { open -> Button(filters.sort.title, open, variant = ButtonVariant.Invisible, leadingIcon = Octicons.SortDesc16) }
    }
}
