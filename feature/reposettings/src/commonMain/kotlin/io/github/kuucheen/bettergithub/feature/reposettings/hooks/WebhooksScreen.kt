package io.github.kuucheen.bettergithub.feature.reposettings.hooks

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.feature.reposettings.CardsPlaceholder
import io.github.kuucheen.bettergithub.feature.reposettings.Choice
import io.github.kuucheen.bettergithub.feature.reposettings.ChoiceRow
import io.github.kuucheen.bettergithub.feature.reposettings.CloseWhenDone
import io.github.kuucheen.bettergithub.feature.reposettings.MutedText
import io.github.kuucheen.bettergithub.feature.reposettings.OnReturn
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsCard
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsColumn
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsForm
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsPage
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsSection
import io.github.kuucheen.bettergithub.feature.reposettings.choices
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Below the address of a webhook. */
internal const val DELIVERIES = "deliveries"

private const val DELETE_TEXT = "It will stop receiving events, and its recent deliveries will be lost. This can't be undone."

@Composable
fun WebhooksScreen(repo: RepoId, model: WebhooksModel = koinViewModel { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    var deleting by remember { mutableStateOf<Webhook?>(null) }
    val open = { detail: String -> navigator.navigate(SettingsSection.Webhooks.route(repo, detail)) }
    OnReturn { model.hooks.refresh() }
    SettingsPage(
        "Webhooks", repo, SettingsSection.Webhooks.path, model,
        actions = { IconButton(Octicons.Plus16, "Add webhook", { open(SettingsSection.NEW) }) },
    ) {
        LoadContent(model.hooks, placeholder = { CardsPlaceholder() }) { hooks ->
            SettingsColumn {
                if (hooks.isEmpty()) {
                    Blankslate(
                        "There are no webhooks",
                        description = "Webhooks allow external services to be notified when certain events happen. GitHub then sends a " +
                            "POST request to each of the URLs you provide.",
                        icon = Octicons.Webhook16,
                    ) { Button("Add webhook", { open(SettingsSection.NEW) }, variant = ButtonVariant.Primary) }
                } else {
                    SettingsCard("Webhooks", "When certain events happen, GitHub sends a POST request to each of these URLs.") {
                        hooks.forEach { hook ->
                            row {
                                WebhookRow(hook, { open("${hook.id}") }) {
                                    listOf(
                                        MenuItem("Edit", Octicons.Pencil16) { open("${hook.id}") },
                                        MenuItem("Recent deliveries", Octicons.History16) { open("${hook.id}/$DELIVERIES") },
                                        MenuItem("Send a ping", Octicons.Broadcast16) { model.ping(hook) },
                                        MenuItem("Delete webhook", Octicons.Trash16, danger = true) { deleting = hook },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    deleting?.let { hook ->
        ConfirmDialog(
            "Delete webhook", "${hook.config.url}\n\n$DELETE_TEXT", "Delete webhook", { model.delete(hook) }, { deleting = null },
            danger = true,
        )
    }
}

@Composable
private fun WebhookRow(hook: Webhook, onClick: () -> Unit, menu: () -> List<MenuItem>) {
    val colors = PrimerTheme.colors.foreground
    val code = hook.lastResponse?.code
    val (icon, color, status) = when {
        !hook.active -> Triple(Octicons.CircleSlash16, colors.muted, "Inactive")
        code == null || code == 0 -> Triple(
            Octicons.DotFill16, colors.muted, hook.lastResponse?.message ?: "This hook has never been triggered.",
        )
        code in 200..399 -> Triple(Octicons.CheckCircle16, colors.success, "Last delivery was successful.")
        else -> Triple(Octicons.Alert16, colors.danger, "Last delivery was not successful. ${hook.lastResponse.message.orEmpty()}".trim())
    }
    ActionListItem(
        onClick = onClick,
        leading = { Octicon(icon, null, tint = color) },
        trailing = { ActionMenu(menu()) { open -> KebabButton(open, contentDescription = "Manage the webhook for ${hook.config.url}") } },
    ) {
        Text(
            hook.config.url.substringAfter("://"), style = PrimerTheme.typography.titleSmall, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        MutedText(eventSummary(hook.events))
        MutedText(status)
    }
}

private fun eventSummary(events: Collection<String>): String = when {
    WebhookDraft.ALL_EVENTS in events -> "All events"
    events.size <= 3 -> events.joinToString(transform = ::eventTitle)
    else -> events.take(2).joinToString(transform = ::eventTitle) + " and ${plural(events.size - 2, "other event")}"
}

private enum class EventChoice(val title: String) {
    Push("Just the push event."),
    All("Send me everything."),
    Selected("Let me select individual events."),
}

@Composable
fun WebhookScreen(repo: RepoId, id: Long?, model: WebhookModel = koinViewModel { parametersOf(repo, id) }) {
    val navigator = LocalNavigator.current
    val running by model.running.collectAsStateWithLifecycle()
    var deleting by rememberSaveable { mutableStateOf(false) }
    val menu = if (id == null) emptyList() else listOf(MenuItem("Delete webhook", Octicons.Trash16, danger = true) { deleting = true })
    CloseWhenDone(model)
    SettingsPage(if (id == null) "Add webhook" else "Manage webhook", repo, "hooks/${id ?: SettingsSection.NEW}", model, menu) {
        LoadContent(model.form, placeholder = { CardsPlaceholder() }) { form ->
            Column {
                SettingsForm(
                    submitText = if (id == null) "Add webhook" else "Update webhook",
                    onSubmit = { model.save(form) },
                    canSubmit = form.isChanged && form.draft.canSave,
                    submitting = WebhookModel.SAVE in running,
                ) {
                    if (id != null) {
                        SettingsCard {
                            row {
                                NavigationRow(
                                    "Recent deliveries", Octicons.History16,
                                    { navigator.navigate(SettingsSection.Webhooks.route(repo, "$id/$DELIVERIES")) },
                                )
                            }
                        }
                    }
                    WebhookFields(form.draft, model::edit)
                }
            }
        }
    }
    if (deleting) ConfirmDialog("Delete webhook", DELETE_TEXT, "Delete webhook", model::delete, { deleting = false }, danger = true)
}

@Composable
private fun WebhookFields(draft: WebhookDraft, edit: (WebhookDraft.() -> WebhookDraft) -> Unit) {
    var disablingSsl by rememberSaveable { mutableStateOf(false) }
    FormField("Payload URL", required = true) {
        TextInput(draft.url, { text -> edit { copy(url = text.trim()) } }, placeholder = "https://example.com/postreceive")
    }
    FormField(
        "Secret",
        hint = if (draft.hasSecret) {
            "There is a secret already. Leave this empty to keep it."
        } else {
            "Signs each delivery, so that its receiver knows it came from GitHub."
        },
    ) {
        // Keyboards learn what is typed unless they know that it is a password.
        TextInput(draft.secret, { text -> edit { copy(secret = text) } }, monospace = true, keyboardType = KeyboardType.Password)
    }
    SettingsCard {
        row {
            ChoiceRow(
                "Content type", listOf(Choice("json", "application/json"), Choice("form", "application/x-www-form-urlencoded")),
                draft.contentType,
                { edit { copy(contentType = it) } },
            )
        }
        row {
            SwitchRow(
                "SSL verification", draft.verifiesSsl, { if (it) edit { copy(verifiesSsl = true) } else disablingSsl = true },
                description = "Verify SSL certificates when delivering payloads.",
            )
        }
        row {
            SwitchRow(
                "Active", draft.active, { edit { copy(active = it) } }, description = "Deliver event details when this hook is triggered.",
            )
        }
    }
    EventsCard(draft.events) { edit { copy(events = it) } }
    if (disablingSsl) {
        ConfirmDialog(
            "Disable SSL verification", "Anyone between GitHub and your server could then read or change what is sent.",
            "Disable, I understand my webhooks may not be secure",
            { edit { copy(verifiesSsl = false) } }, { disablingSsl = false }, danger = true,
        )
    }
}

@Composable
private fun EventsCard(events: Set<String>, onChange: (Set<String>) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    var individual by rememberSaveable { mutableStateOf(events.size != 1) }
    val choice = when {
        WebhookDraft.ALL_EVENTS in events -> EventChoice.All
        individual || events != setOf(WebhookDraft.PUSH) -> EventChoice.Selected
        else -> EventChoice.Push
    }
    SettingsCard("Which events would you like to trigger this webhook?") {
        choices(EventChoice.entries.map { Choice(it, it.title) }, choice) {
            individual = it == EventChoice.Selected
            when (it) {
                EventChoice.Push -> onChange(setOf(WebhookDraft.PUSH))
                EventChoice.All -> onChange(setOf(WebhookDraft.ALL_EVENTS))
                EventChoice.Selected -> {
                    if (WebhookDraft.ALL_EVENTS in events) onChange(setOf(WebhookDraft.PUSH))
                    picking = true
                }
            }
        }
        if (choice == EventChoice.Selected) {
            row {
                ActionListItem(
                    plural(events.size, "event"), description = events.joinToString(transform = ::eventTitle), icon = Octicons.Pencil16,
                    onClick = { picking = true },
                )
            }
        }
    }
    if (picking) {
        SelectPanel(
            title = "Events",
            items = (webhookEvents + events - WebhookDraft.ALL_EVENTS).distinct(),
            selected = events - WebhookDraft.ALL_EVENTS,
            onApply = { if (it.isNotEmpty()) onChange(it) },
            onDismiss = { picking = false },
            searchText = ::eventTitle,
        ) { Text(eventTitle(it)) }
    }
}
