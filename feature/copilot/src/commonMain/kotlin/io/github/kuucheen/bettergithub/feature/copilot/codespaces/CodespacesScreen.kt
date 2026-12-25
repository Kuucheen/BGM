package io.github.kuucheen.bettergithub.feature.copilot.codespaces

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.copilot.shared.PollWhileVisible
import io.github.kuucheen.bettergithub.feature.copilot.shared.RepositoryPicker
import io.github.kuucheen.bettergithub.feature.copilot.shared.shareItems
import kotlin.time.Duration.Companion.seconds
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun CodespacesScreen(model: CodespacesModel = koinViewModel()) {
    val navigator = LocalNavigator.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var creating by rememberSaveable { mutableStateOf(false) }
    ShowMessages(model)
    if (creating) {
        NewCodespacePage(
            onCreated = {
                creating = false
                model.setFilter(CodespaceFilter())
            },
            onClose = { creating = false },
        )
        return
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("Codespaces", onBack = navigator::back, divider = false) {
            val menu = navigator.webUrl(Route.Codespaces)?.let(navigator::shareItems).orEmpty()
            if (menu.isNotEmpty()) ActionMenu(menu) { open -> KebabButton(open) }
        }
        UnderlineNav(listOf(NavTab("Codespaces", Octicons.Codespaces16), NavTab("Secrets", Octicons.Key16)), tab, { tab = it })
        Box(Modifier.weight(1f)) {
            if (tab == 0) {
                CodespaceList(model)
                Button(
                    "New codespace",
                    { creating = true },
                    Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp),
                    variant = ButtonVariant.Primary,
                    leadingIcon = Octicons.Plus16,
                )
            } else {
                SecretList(model)
            }
        }
    }
}

@Composable
private fun CodespaceList(model: CodespacesModel) {
    val state by model.codespaces.state.collectAsStateWithLifecycle()
    val filter by model.filter.collectAsStateWithLifecycle()
    var openName by remember { mutableStateOf<String?>(null) }
    PollWhileVisible(state.items.any { it.isChanging }, 4.seconds, model::poll)
    PagedList(
        pager = model.codespaces,
        key = Codespace::name,
        contentPadding = PaddingValues(bottom = 88.dp),
        header = { item(key = "filters") { CodespaceFilters(filter, model) } },
        empty = {
            Blankslate(
                if (filter == CodespaceFilter()) "No codespaces yet" else "No codespaces match these filters",
                description = "A codespace is a development environment in the cloud that opens in the browser.",
                icon = Octicons.Codespaces24,
            )
        },
    ) { codespace -> CodespaceRow(codespace, showOwner = filter.organization != null) { openName = codespace.name } }
    state.items.firstOrNull { it.name == openName }?.let { CodespaceSheet(it, model, isOwn = filter.organization == null) { openName = null } }
}

@Composable
private fun CodespaceFilters(filter: CodespaceFilter, model: CodespacesModel) {
    val organizations by model.organizations.state.collectAsStateWithLifecycle()
    var choosing by remember { mutableStateOf(false) }
    val logins = organizations.valueOrNull.orEmpty()
    FilterBar {
        if (logins.isNotEmpty()) {
            val owners = listOf(MenuItem("My codespaces", selected = filter.organization == null) { model.setFilter(CodespaceFilter()) }) +
                logins.map { MenuItem(it, selected = it == filter.organization) { model.setFilter(CodespaceFilter(organization = it)) } }
            ActionMenu(owners) { open ->
                FilterChip(filter.organization ?: "My codespaces", filter.organization != null, open, icon = Octicons.Organization16)
            }
        }
        if (filter.organization == null) {
            FilterChip(filter.repository?.repo?.toString() ?: "Repository", filter.repository != null, { choosing = true }, icon = Octicons.Repo16)
            if (filter.repository != null) {
                FilterChip("Clear", false, { model.setFilter(CodespaceFilter()) }, icon = Octicons.X16, dropdown = false)
            }
        }
    }
    if (choosing) {
        RepositoryPicker(filter.repository, { model.setFilter(CodespaceFilter(repository = it)) }, { choosing = false })
    }
}

@Composable
internal fun CodespaceState.color(): Color = when {
    this == CodespaceState.Available -> PrimerTheme.colors.foreground.success
    this == CodespaceState.Failed || this == CodespaceState.Unavailable -> PrimerTheme.colors.foreground.danger
    isChanging -> PrimerTheme.colors.foreground.attention
    else -> PrimerTheme.colors.foreground.muted
}

@Composable
internal fun CodespaceStateLabel(codespace: Codespace) = Label(
    codespace.state.title,
    variant = when {
        codespace.state == CodespaceState.Available -> LabelVariant.Success
        codespace.state == CodespaceState.Failed -> LabelVariant.Danger
        codespace.isChanging -> LabelVariant.Attention
        else -> LabelVariant.Muted
    },
)

@Composable
private fun CodespaceRow(codespace: Codespace, showOwner: Boolean, onClick: () -> Unit) {
    val typography = PrimerTheme.typography
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        onClick = onClick,
        verticalAlignment = Alignment.Top,
        leading = { Octicon(Octicons.Codespaces16, null, Modifier.padding(top = 2.dp), tint = codespace.state.color()) },
        trailing = { CodespaceStateLabel(codespace) },
    ) {
        val place = listOfNotNull(codespace.owner.login.takeIf { showOwner }, codespace.repo?.toString() ?: "Not published yet")
        Text(place.joinToString(" · "), style = typography.caption, color = muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        Text(codespace.title, style = typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(4.dp)) {
            codespace.gitStatus.ref?.let { IconText(it, Octicons.GitBranch16) }
            codespace.changes?.let { IconText(it, Octicons.FileDiff16, color = PrimerTheme.colors.foreground.attention) }
            codespace.machine?.let { IconText(it.displayName, Octicons.Cpu16) }
            codespace.lastUsedAt?.let { IconText("Last used ${it.relativeTime()}", Octicons.Clock16) }
        }
    }
}
