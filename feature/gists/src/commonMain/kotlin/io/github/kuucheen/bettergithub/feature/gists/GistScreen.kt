package io.github.kuucheen.bettergithub.feature.gists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.UserRow
import io.github.kuucheen.bettergithub.core.ui.rememberCopy
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private enum class GistTab(val title: String) { Code("Code"), Comments("Comments"), Revisions("Revisions"), Stars("Stars"), Forks("Forks") }

@Composable
fun GistScreen(name: String, model: GistModel = koinViewModel { parametersOf(name) }) {
    val navigator = LocalNavigator.current
    val state by model.gist.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(GistTab.Code) }
    var fullScreenFile by rememberSaveable { mutableStateOf<String?>(null) }
    val codeListState = rememberLazyListState()
    val gist = state.valueOrNull
    ShowMessages(model)

    val file = gist?.files?.firstOrNull { it.name == fullScreenFile }
    if (file != null) {
        NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None)) { fullScreenFile = null }
        GistFileScreen(file, model, onClose = { fullScreenFile = null })
        return
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(
            title = gist?.title ?: "Gist",
            subtitle = gist?.owner?.login,
            onBack = navigator::back,
            divider = false,
            actions = { if (gist != null) GistMenu(gist, model) },
        )
        UnderlineNav(
            tabs = GistTab.entries.map { NavTab(it.title, count = gist?.count(it)) },
            selectedIndex = tab.ordinal,
            onSelect = { tab = GistTab.entries[it] },
        )
        LoadContent(model.gist) { loaded ->
            when (tab) {
                GistTab.Code -> GistFiles(loaded, model, codeListState) { fullScreenFile = it.name }
                GistTab.Comments -> GistComments(loaded) { change -> model.gist.update { it.copy(comments = it.comments + change) } }
                GistTab.Revisions -> GistRevisions(loaded, model)
                GistTab.Stars -> PagedList(
                    pager = model.stargazers,
                    key = { it.login },
                    empty = { Blankslate("No stars yet", icon = Octicons.Star24) },
                ) { UserRow(it) }
                GistTab.Forks -> PagedList(
                    pager = model.forks,
                    key = { it.name },
                    empty = { Blankslate("No forks yet", icon = Octicons.RepoForked24) },
                ) { ForkRow(it) }
            }
        }
    }
}

private fun GistDetails.count(tab: GistTab): Int? = when (tab) {
    GistTab.Comments -> comments
    GistTab.Stars -> stars
    GistTab.Forks -> forks
    GistTab.Code, GistTab.Revisions -> null
}

@Composable
private fun GistMenu(gist: GistDetails, model: GistModel) {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    var askDelete by remember { mutableStateOf(false) }
    val items = buildList {
        if (gist.isMine) {
            add(MenuItem("Edit", Octicons.Pencil16) { navigator.navigate(Route.EditGist(gist.name)) })
        }
        add(MenuItem("Share", Octicons.ShareAndroid16, startsGroup = gist.isMine) { navigator.share(gist.webUrl) })
        add(MenuItem("Copy link", Octicons.Link16) { copy(gist.webUrl, "Link copied") })
        add(MenuItem("Copy embed code", Octicons.Code16) { copy(gist.embedCode, "Embed code copied") })
        add(MenuItem("Copy clone URL", Octicons.Copy16) { copy(gist.cloneUrl, "Clone URL copied") })
        add(MenuItem("Download ZIP", Octicons.FileZip16) { model.downloadAll(gist) })
        add(MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(gist.webUrl) })
        if (gist.isMine) {
            if (!gist.isPublic) {
                val edit = "${gist.webUrl}/edit"
                add(MenuItem("Make public", Octicons.Globe16, description = "On github.com", startsGroup = true) { navigator.openInBrowser(edit) })
            }
            add(MenuItem("Delete", Octicons.Trash16, danger = true, startsGroup = gist.isPublic) { askDelete = true })
        }
    }
    ActionMenu(items) { open -> KebabButton(open) }
    if (askDelete) {
        ConfirmDialog(
            title = "Delete gist?",
            text = "Are you sure you want to delete ${gist.title}? Its files, revisions and comments will be gone for good.",
            confirmText = "Delete",
            onConfirm = { model.delete(navigator::back) },
            onDismiss = { askDelete = false },
            danger = true,
        )
    }
}

@Composable
private fun ForkRow(fork: GistFork) {
    val navigator = LocalNavigator.current
    ActionListItem(
        onClick = { navigator.navigate(Route.Gist(fork.name)) },
        leading = { Avatar(fork.owner.avatarUrl, null, size = 32.dp) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(fork.owner.login, style = PrimerTheme.typography.titleSmall)
            fork.createdAt?.let {
                Text("Forked ${it.relativeTime()}", style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
            }
        }
    }
}
