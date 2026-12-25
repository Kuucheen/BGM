package io.github.kuucheen.bettergithub.feature.copilot.automations

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonText
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.DetailRow
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.copilot.shared.WebsiteRow
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
internal fun AutomationList(repo: RepoId?, model: AutomationsModel = koinViewModel(key = "automations") { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    val open by model.open.collectAsStateWithLifecycle()
    val webUrl = navigator.webUrl(Route.AgentTasks(repo))
    ShowMessages(model)
    PagedList(
        pager = model.automations,
        key = Automation::id,
        header = {
            if (webUrl != null) {
                item(key = "website") {
                    WebsiteRow("New automation", "Set up and edit automations on github.com", { navigator.openInBrowser(webUrl) })
                    Divider()
                }
            }
        },
        empty = {
            Blankslate(
                "No automations yet",
                description = "Automations let Copilot work on a schedule, or when something happens in a repository.",
                icon = Octicons.Workflow24,
            )
        },
    ) { AutomationRow(it, showRepo = repo == null) { model.open(it) } }
    open?.let { AutomationSheet(it, model) }
}

@Composable
private fun AutomationRow(automation: Automation, showRepo: Boolean, onClick: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        onClick = onClick,
        verticalAlignment = Alignment.Top,
        leading = {
            val tint = if (automation.isEnabled) PrimerTheme.colors.foreground.success else muted
            Octicon(Octicons.Workflow16, null, Modifier.padding(top = 2.dp), tint = tint)
        },
        trailing = { if (!automation.isEnabled) Label("Disabled", variant = LabelVariant.Muted) },
    ) {
        if (showRepo) {
            Text("${automation.repo}", style = PrimerTheme.typography.caption, color = muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        }
        Text(automation.name, style = PrimerTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            automation.triggers.joinToString(" · ") { it.title }.ifEmpty { "Only runs manually" },
            Modifier.padding(top = 2.dp),
            style = PrimerTheme.typography.caption,
            color = muted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AutomationSheet(open: OpenAutomation, model: AutomationsModel) {
    val automation = open.automation
    var deleting by remember { mutableStateOf(false) }
    BottomSheet(model::close, automation.name) {
        if (open.canManage) {
            SwitchRow("Enabled", automation.isEnabled, { model.setEnabled(automation, it) })
            Divider()
        }
        DetailRow("Visibility") {
            Text(if (automation.isShared) "Shared with everyone who can see the repository" else "Personal, only you can see it")
        }
        DetailRow("Runs") {
            if (automation.triggers.isEmpty()) Text("Only when somebody starts it")
            automation.triggers.forEach { TriggerText(it) }
        }
        DetailRow("Prompt") {
            if (automation.prompt == null) SkeletonText(width = 240.dp) else Text(automation.prompt)
        }
        automation.model?.let { DetailRow("Model") { Text(it) } }
        if (automation.tools.isNotEmpty()) DetailRow("Tools") { Text(automation.tools.joinToString()) }
        if (open.canManage) {
            Divider(Modifier.padding(vertical = 8.dp))
            RunForm(automation, model)
            ActionListItem("Delete automation", icon = Octicons.Trash16, danger = true, onClick = { deleting = true })
        }
    }
    if (deleting) {
        ConfirmDialog(
            title = "Delete ${automation.name}?",
            text = "Copilot stops running it. Tasks it has already started stay.",
            confirmText = "Delete automation",
            onConfirm = { model.delete(automation) },
            onDismiss = { deleting = false },
            danger = true,
        )
    }
}

@Composable
private fun TriggerText(trigger: Trigger) {
    Column {
        Text(trigger.title)
        trigger.conditions.forEach { Text(it, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted) }
    }
}

@Composable
private fun RunForm(automation: Automation, model: AutomationsModel) {
    val navigator = LocalNavigator.current
    val running by model.running.collectAsStateWithLifecycle()
    var context by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        TextInput(context, { context = it }, placeholder = "More context for this run (optional)", minLines = 2)
        Button(
            "Run now",
            { model.run(automation, context, navigator::navigate) },
            Modifier.fillMaxWidth(),
            variant = ButtonVariant.Primary,
            leadingIcon = Octicons.Play16,
            loading = AutomationsModel.RUN in running,
        )
    }
}
