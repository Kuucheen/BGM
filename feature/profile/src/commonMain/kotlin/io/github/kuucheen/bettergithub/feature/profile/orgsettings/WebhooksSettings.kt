package io.github.kuucheen.bettergithub.feature.profile.orgsettings

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Serializable
data class OrgWebhook(val id: Long, val active: Boolean, val events: List<String> = emptyList(), val config: Config = Config()) {
    @Serializable
    data class Config(val url: String? = null)

    val eventSummary: String
        get() = when {
            "*" in events -> "All events"
            events.size <= 3 -> events.joinToString()
            else -> "${events.take(2).joinToString()} and ${plural(events.size - 2, "other event")}"
        }
}

class WebhooksSettingsModel(org: String, private val github: GitHubClient) : ScreenModel() {
    private val path = "/orgs/$org/hooks"

    val webhooks: Pager<OrgWebhook> = pager(OrgWebhook::id) { cursor -> github.getPage(path, cursor) }

    fun setActive(webhook: OrgWebhook, active: Boolean) {
        if ("${webhook.id}" in running.value) return
        val show = { value: Boolean -> webhooks.update { all -> all.map { if (it.id == webhook.id) it.copy(active = value) else it } } }
        show(active)
        action("${webhook.id}", onError = { show(!active) }) { github.patch<Unit>("$path/${webhook.id}", jsonBody("active" to active)) }
    }

    fun ping(webhook: OrgWebhook) = action("${webhook.id}") {
        github.post<Unit>("$path/${webhook.id}/pings")
        showMessage("Sent a ping event")
    }

    fun delete(webhook: OrgWebhook) = action("${webhook.id}") {
        github.delete("$path/${webhook.id}")
        webhooks.update { all -> all.filter { it.id != webhook.id } }
    }
}

@Composable
internal fun WebhooksSettings(org: String, model: WebhooksSettingsModel = koinViewModel { parametersOf(org) }) {
    var deleted by remember { mutableStateOf<OrgWebhook?>(null) }
    OrgSettingsPage(org, OrgSettingsSection.Webhooks, model) {
        PagedList(
            pager = model.webhooks,
            key = { it.id },
            empty = {
                Blankslate("No webhooks", description = "They tell other services when something happens in $org.", icon = Octicons.Webhook16)
            },
        ) { WebhookRow(org, it, model) { deleted = it } }
    }
    deleted?.let { webhook ->
        ConfirmDialog(
            title = "Delete webhook?",
            text = "${webhook.config.url.orEmpty()} won't be told about events any more.",
            confirmText = "Delete webhook",
            onConfirm = { model.delete(webhook) },
            onDismiss = { deleted = null },
            danger = true,
        )
    }
}

@Composable
private fun WebhookRow(org: String, webhook: OrgWebhook, model: WebhooksSettingsModel, onDelete: () -> Unit) {
    val navigator = LocalNavigator.current
    val colors = PrimerTheme.colors.foreground
    val menu = listOf(
        MenuItem("Send a ping", Octicons.PaperAirplane16) { model.ping(webhook) },
        if (webhook.active) {
            MenuItem("Disable", Octicons.CircleSlash16) { model.setActive(webhook, false) }
        } else {
            MenuItem("Enable", Octicons.Check16) { model.setActive(webhook, true) }
        },
        MenuItem("Edit on the web", Octicons.LinkExternal16) {
            navigator.openInBrowser(navigator.settingsUrl(org, "${OrgSettingsSection.Webhooks.path}/${webhook.id}"))
        },
        MenuItem("Delete", Octicons.Trash16, danger = true, startsGroup = true, onClick = onDelete),
    )
    ActionListItem(
        leading = {
            if (webhook.active) {
                Octicon(Octicons.CheckCircle16, "Active", tint = colors.success)
            } else {
                Octicon(Octicons.CircleSlash16, "Disabled", tint = colors.muted)
            }
        },
        trailing = { ActionMenu(menu) { open -> KebabButton(open) } },
    ) {
        Text(webhook.config.url.orEmpty().substringAfter("://"), maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        MutedText(webhook.eventSummary)
    }
}
