package io.github.kuucheen.bettergithub.feature.issues.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.conversation.IssueTypeLabel
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.IssueLabel
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.style
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import org.koin.compose.koinInject

/**
 * Picks the values of one filter. [load] gets what the user typed, or null. With [noneText] the user can also ask for
 * issues without any value; then [onApply] gets null. Tapping the only chosen value again removes the filter.
 */
@Composable
internal fun FilterPanel(
    title: String,
    selected: Set<String>,
    onApply: (Set<String>?) -> Unit,
    onDismiss: () -> Unit,
    multiSelect: Boolean = false,
    noneText: String? = null,
    noneSelected: Boolean = false,
    load: suspend GitHubClient.(search: String?) -> List<FilterOption>,
) {
    val github = koinInject<GitHubClient>()
    var search by remember { mutableStateOf("") }
    var options by remember { mutableStateOf<Map<String, FilterOption>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(search) {
        loading = true
        if (search.isNotEmpty()) delay(TYPING_PAUSE)
        try {
            options = github.load(search.trim().ifEmpty { null }).associateBy { it.value }
            error = null
        } catch (e: GitHubException) {
            options = emptyMap()
            error = e.message
        }
        loading = false
    }
    val initial = remember { if (noneSelected) setOf(NONE) else selected }
    val none = listOfNotNull(NONE.takeIf { noneText != null && search.isBlank() })
    SelectPanel(
        title = title,
        items = none + if (search.isBlank()) (selected + options.keys).toList() else options.keys.toList(),
        selected = initial,
        onApply = { chosen ->
            when {
                !multiSelect && chosen == initial -> onApply(emptySet())
                NONE in chosen && NONE !in initial -> onApply(null)
                else -> onApply(chosen - NONE)
            }
        },
        onDismiss = onDismiss,
        searchText = { it },
        multiSelect = multiSelect,
        loading = loading && options.isEmpty(),
        emptyText = error ?: "Nothing matches",
        onSearch = { search = it },
    ) { value ->
        if (value == NONE) {
            Text(noneText.orEmpty(), style = PrimerTheme.typography.titleSmall)
        } else {
            OptionContent(options[value] ?: FilterOption(value))
        }
    }
}

@Composable
private fun OptionContent(option: FilterOption) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (option.avatarUrl != null) Avatar(option.avatarUrl, null, size = 24.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when {
                option.label != null -> IssueLabel(option.label.name, option.label.color)
                option.type != null -> IssueTypeLabel(option.type)
                else -> Text(option.title, style = PrimerTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (!option.description.isNullOrBlank()) {
                Text(
                    option.description,
                    style = PrimerTheme.typography.caption,
                    color = PrimerTheme.colors.foreground.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Stands for "no value" in the list of the panel. */
private const val NONE = ""
private const val TYPING_PAUSE = 250L
