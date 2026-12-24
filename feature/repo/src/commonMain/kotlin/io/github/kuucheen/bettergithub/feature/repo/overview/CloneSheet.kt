package io.github.kuucheen.bettergithub.feature.repo.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SegmentedControl
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoOverviewQuery
import io.github.kuucheen.bettergithub.feature.repo.rememberCopy

internal enum class CloneProtocol(val title: String, val hint: String) {
    Https("HTTPS", "Clone using the web URL."),
    Ssh("SSH", "Use a password-protected SSH key."),
    Cli("GitHub CLI", "Work fast with our official CLI."),
    ;

    fun address(repository: RepoOverviewQuery.Repository): String = when (this) {
        Https -> "${repository.url}.git"
        Ssh -> repository.sshUrl
        Cli -> "gh repo clone ${repository.id()}"
    }
}

/** What the green Code button offers. */
@Composable
internal fun CloneSheet(repository: RepoOverviewQuery.Repository, onDownloadZip: () -> Unit, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    BottomSheet(onDismiss, title = "Clone") {
        CloneAddress(repository, Modifier.padding(16.dp))
        Divider()
        ActionListItem("Codespaces", icon = Octicons.Codespaces16, description = "Your workspaces in the cloud", onClick = {
            onDismiss()
            navigator.navigate(Route.Codespaces)
        })
        ActionListItem("Download ZIP", icon = Octicons.Download16, onClick = {
            onDismiss()
            onDownloadZip()
        })
    }
}

/** The address of the repository for one of the protocols, with a button that copies it. */
@Composable
internal fun CloneAddress(repository: RepoOverviewQuery.Repository, modifier: Modifier = Modifier) {
    var protocol by rememberSaveable { mutableIntStateOf(0) }
    val selected = CloneProtocol.entries[protocol]
    Column(modifier, Arrangement.spacedBy(12.dp)) {
        SegmentedControl(CloneProtocol.entries.map { it.title }, protocol, { protocol = it })
        CopyField(selected.address(repository))
        Text(selected.hint, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
    }
}

@Composable
internal fun CopyField(text: String, modifier: Modifier = Modifier) {
    val copy = rememberCopy()
    val colors = PrimerTheme.colors
    Row(
        modifier.fillMaxWidth().background(colors.background.muted, PrimerShape).border(
            1.dp, colors.border.default, PrimerShape,
        ).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SelectionContainer(Modifier.weight(1f)) {
            Text(
                text,
                Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                style = PrimerTheme.typography.codeBlock,
                softWrap = false,
            )
        }
        IconButton(Octicons.Copy16, "Copy", { copy(text) }, iconSize = 16.dp)
    }
}
