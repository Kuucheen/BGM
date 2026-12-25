package io.github.kuucheen.bettergithub.feature.profile.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatDateTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.StatusFields

@Composable
internal fun StatusSheet(current: StatusFields?, model: ProfileModel, onDismiss: () -> Unit) {
    var draft by remember {
        mutableStateOf(
            StatusDraft(
                emoji = current?.emojiText().orEmpty(),
                message = current?.message.orEmpty(),
                isBusy = current?.indicatesLimitedAvailability == true,
                organizationId = current?.organization?.id,
                expiresAt = current?.expiresAt,
            ),
        )
    }
    val running by model.running.collectAsStateWithLifecycle()
    val isSaving = ProfileModel.STATUS in running
    BottomSheet(onDismiss, title = if (current == null) "Set status" else "Edit status") {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
            TextInput(draft.emoji, { draft = draft.copy(emoji = it) }, Modifier.width(64.dp), placeholder = "🙂")
            TextInput(draft.message, { draft = draft.copy(message = it.take(MAX_LENGTH)) }, Modifier.weight(1f), placeholder = "What's happening?")
        }
        if (draft.isEmpty) {
            suggestedStatuses.forEach { suggestion ->
                ActionListItem("${suggestion.emoji}  ${suggestion.message}", onClick = { draft = draft.copy(emoji = suggestion.emoji, message = suggestion.message) })
            }
        }
        CheckboxRow(
            "Busy",
            draft.isBusy,
            { draft = draft.copy(isBusy = it) },
            Modifier.padding(horizontal = 16.dp),
            description = "When others mention you, assign you, or request your review, GitHub will let them know that you have limited availability.",
        )
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
            val end = draft.expiresAt
            val choices = StatusExpiry.entries.map { expiry ->
                MenuItem(expiry.title, selected = end == null && expiry == draft.expiry) { draft = draft.copy(expiry = expiry, expiresAt = null) }
            }
            ActionMenu(choices) { open ->
                FilterChip("Clear status: ${end?.formatDateTime() ?: draft.expiry.title.lowercase()}", end != null || draft.expiry != StatusExpiry.Never, open)
            }
            StatusAudience(draft, model) { draft = draft.copy(organizationId = it) }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Button("Clear status", { model.setStatus(StatusDraft(), onDismiss) }, Modifier.weight(1f), enabled = current != null && !isSaving)
            Button(
                "Set status",
                { model.setStatus(draft, onDismiss) },
                Modifier.weight(1f),
                variant = ButtonVariant.Primary,
                enabled = !draft.isEmpty,
                loading = isSaving,
            )
        }
    }
}

@Composable
private fun StatusAudience(draft: StatusDraft, model: ProfileModel, onChange: (organizationId: String?) -> Unit) {
    val state by model.statusOrganizations.state.collectAsStateWithLifecycle()
    val organizations = state.valueOrNull.orEmpty()
    if (organizations.isEmpty()) return
    val items = listOf(MenuItem("Everyone", selected = draft.organizationId == null) { onChange(null) }) +
        organizations.map { MenuItem(it.login, selected = it.id == draft.organizationId) { onChange(it.id) } }
    ActionMenu(items) { open ->
        val chosen = organizations.firstOrNull { it.id == draft.organizationId }
        FilterChip("Visible to ${chosen?.login ?: "everyone"}", chosen != null, open)
    }
}

/** GitHub refuses longer messages. */
private const val MAX_LENGTH = 80
