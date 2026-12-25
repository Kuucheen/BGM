package io.github.kuucheen.bettergithub.feature.reposettings.hooks

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatDateTime
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.feature.reposettings.CloseWhenDone
import io.github.kuucheen.bettergithub.feature.reposettings.MutedText
import io.github.kuucheen.bettergithub.feature.reposettings.OnReturn
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsPage
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsSection
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun DeliveriesScreen(repo: RepoId, hookId: Long, model: DeliveriesModel = koinViewModel { parametersOf(repo, hookId) }) {
    val navigator = LocalNavigator.current
    OnReturn { model.deliveries.refresh() }
    SettingsPage("Recent deliveries", repo, "hooks/$hookId?tab=deliveries", model) {
        PagedList(
            pager = model.deliveries,
            key = Delivery::id,
            empty = { Blankslate("No recent deliveries", description = "GitHub keeps them for a few days.", icon = Octicons.History24) },
        ) { delivery ->
            ActionListItem(
                onClick = { navigator.navigate(SettingsSection.Webhooks.route(repo, "$hookId/$DELIVERIES/${delivery.id}")) },
                leading = { DeliveryIcon(delivery.succeeded) },
            ) {
                Text(delivery.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val status = if (delivery.statusCode == 0) delivery.status else "${delivery.statusCode} ${delivery.status}"
                MutedText(
                    listOfNotNull(
                        status, delivery.deliveredAt.relativeTime(), "redelivery".takeIf { delivery.redelivery },
                    ).joinToString(" · "),
                )
            }
        }
    }
}

@Composable
private fun DeliveryIcon(succeeded: Boolean) {
    val colors = PrimerTheme.colors.foreground
    if (succeeded) Octicon(
        Octicons.CheckCircleFill16, "Successful", tint = colors.success,
    ) else Octicon(Octicons.AlertFill16, "Failed", tint = colors.danger)
}

@Composable
fun DeliveryScreen(repo: RepoId, hookId: Long, id: Long, model: DeliveryModel = koinViewModel { parametersOf(repo, hookId, id) }) {
    val running by model.running.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var redelivering by rememberSaveable { mutableStateOf(false) }
    CloseWhenDone(model)
    SettingsPage(
        "Delivery", repo, "hooks/$hookId?tab=deliveries", model,
        actions = { Button(
            "Redeliver", { redelivering = true }, leadingIcon = Octicons.Sync16, loading = DeliveryModel.REDELIVER in running,
        ) },
    ) {
        LoadContent(model.delivery) { delivery ->
            val message = if (tab == 0) delivery.request else delivery.response
            val headers = remember(message) { message.headers.orEmpty().map { (name, value) -> "$name: ${value.readable()}" } }
            // Payloads can have thousands of lines, so each one is an entry of the list.
            val payload = remember(message) { message.payload?.readable().orEmpty().lines() }
            SelectionContainer {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                    item { DeliverySummary(delivery) }
                    item {
                        UnderlineNav(
                            listOf(NavTab("Request"), NavTab("Response ${delivery.statusCode.takeIf { it > 0 } ?: ""}".trim())), tab,
                            { tab = it },
                        )
                        Divider(color = PrimerTheme.colors.border.default)
                    }
                    lines("Headers", headers)
                    lines(if (tab == 0) "Payload" else "Body", payload)
                }
            }
        }
    }
    if (redelivering) {
        ConfirmDialog(
            "Redeliver payload?", "The payload will be delivered to the webhook again, using its current settings.",
            "Yes, redeliver this payload", model::redeliver, { redelivering = false },
        )
    }
}

@Composable
private fun DeliverySummary(delivery: DeliveryDetails) {
    ActionListItem(leading = { DeliveryIcon(delivery.succeeded) }) {
        Text(
            if (delivery.action == null) delivery.event else "${delivery.event}.${delivery.action}",
            style = PrimerTheme.typography.titleSmall,
        )
        if (delivery.url != null) MutedText(delivery.url)
        MutedText("${delivery.deliveredAt.formatDateTime()} · ${delivery.status} · completed in ${delivery.duration} seconds")
    }
}

private fun LazyListScope.lines(title: String, lines: List<String>) {
    item(key = title) { SectionHeader(title) }
    items(lines) { Text(it, Modifier.padding(horizontal = 16.dp), style = PrimerTheme.typography.codeBlock) }
}

private val prettyJson = Json { prettyPrint = true }

/** Payloads arrive either as JSON or as the text a server answered with. */
private fun JsonElement.readable(): String = when (this) {
    JsonNull -> ""
    is JsonPrimitive -> content
    else -> prettyJson.encodeToString(JsonElement.serializer(), this)
}
