package io.github.kuucheen.bettergithub.feature.home

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.data.Preference
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Checkbox
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader

/** The [Arrangement] stored in this preference, which is kept up to date. */
@Composable
fun <E : Enum<E>> Preference<String>.arrangement(entries: List<E>): Arrangement<E> {
    val text by flow.collectAsStateWithLifecycle()
    return remember(text) { Arrangement.parse(text, entries) }
}

/** Lets the user choose and order the sections of the start page and the entries of "My work". */
@Composable
fun CustomizeSheet(settings: HomeSettings, onDismiss: () -> Unit) {
    BottomSheet(onDismiss, title = "Customize home") {
        SectionHeader("Sections")
        ArrangementEditor(settings.sections, HomeSection.entries, { it.title }) { Text(it.title) }
        Divider(Modifier.padding(top = 8.dp))
        SectionHeader("My work")
        ArrangementEditor(settings.workItems, WorkItem.entries, { it.title }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Octicon(it.icon, null, Modifier.padding(end = 10.dp), tint = it.color)
                Text(it.title)
            }
        }
    }
}

@Composable
private fun <E : Enum<E>> ArrangementEditor(preference: Preference<String>, entries: List<E>, name: (E) -> String, label: @Composable (E) -> Unit) {
    val arrangement = preference.arrangement(entries)
    ReorderableColumn(arrangement.order, name, { preference.value = arrangement.copy(order = it).serialize() }) { entry, handle ->
        ActionListItem(
            onClick = { preference.value = arrangement.toggle(entry).serialize() },
            leading = { Checkbox(entry !in arrangement.hidden, null) },
            trailing = handle,
        ) { label(entry) }
    }
}

/** Chooses what the activity feed contains. */
@Composable
fun ActivityFilterSheet(hidden: Set<ActivityKind>, onChange: (ActivityKind, hidden: Boolean) -> Unit, onDismiss: () -> Unit) {
    BottomSheet(onDismiss, title = "Show in activity") {
        ActivityKind.entries.forEach { kind ->
            val visible = kind !in hidden
            ActionListItem(
                text = kind.title,
                description = kind.description,
                icon = kind.icon,
                iconTint = PrimerTheme.colors.foreground.muted,
                onClick = { onChange(kind, visible) },
                trailing = { Checkbox(visible, null) },
            )
        }
    }
}
