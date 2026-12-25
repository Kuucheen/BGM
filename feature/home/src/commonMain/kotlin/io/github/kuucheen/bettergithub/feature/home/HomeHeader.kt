package io.github.kuucheen.bettergithub.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route

/** Avatar for switching accounts, the way to the search, and the menu for creating things. */
@Composable
fun HomeHeader(accounts: AccountManager) {
    val colors = PrimerTheme.colors
    val state by accounts.state.collectAsStateWithLifecycle()
    var showAccounts by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(colors.component.headerBg).windowInsetsPadding(WindowInsets.statusBars)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = "Switch account", role = Role.Button) { showAccounts = true }, Alignment.Center) {
                Avatar(state.active?.avatarUrl, "Your accounts", size = 32.dp)
            }
            SearchField(Modifier.weight(1f))
            CreateMenu()
        }
        Divider(color = colors.border.default)
    }
    if (showAccounts) AccountSheet(accounts) { showAccounts = false }
}

/** Looks like a text field, but opens the search screen, which has the real one. */
@Composable
private fun SearchField(modifier: Modifier) {
    val navigator = LocalNavigator.current
    val colors = PrimerTheme.colors
    Row(
        modifier
            .height(44.dp)
            .clip(PrimerShape)
            .background(colors.background.default)
            .border(1.dp, colors.border.default, PrimerShape)
            .clickable(role = Role.Button) { navigator.navigate(Route.Search()) }
            .padding(horizontal = 12.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Octicon(Octicons.Search16, null, tint = colors.foreground.muted)
        Text("Search or jump to…", color = colors.foreground.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CreateMenu() {
    val navigator = LocalNavigator.current
    var pickingRepo by rememberSaveable { mutableStateOf(false) }
    fun openWeb(path: String) = navigator.webUrl(Route.Home)?.let { navigator.openInBrowser("${it.trimEnd('/')}/$path") }
    val items = listOf(
        MenuItem("New issue", Octicons.IssueOpened16) { pickingRepo = true },
        MenuItem("New repository", Octicons.Repo16) { navigator.navigate(Route.NewRepo) },
        MenuItem("Import repository", Octicons.RepoPush16, description = "Opens in the browser") { openWeb("new/import") },
        MenuItem("New codespace", Octicons.Codespaces16, startsGroup = true) { navigator.navigate(Route.Codespaces) },
        MenuItem("New gist", Octicons.CodeSquare16) { navigator.navigate(Route.EditGist()) },
        MenuItem("New organization", Octicons.Organization16, description = "Opens in the browser", startsGroup = true) { openWeb("organizations/plan") },
    )
    ActionMenu(items) { open -> IconButton(Octicons.Plus24, "Create new…", open, iconSize = 22.dp) }
    if (pickingRepo) {
        RepoPickerSheet(
            title = "New issue in…",
            onPick = {
                pickingRepo = false
                navigator.navigate(Route.NewIssue(it))
            },
            onDismiss = { pickingRepo = false },
        )
    }
}
