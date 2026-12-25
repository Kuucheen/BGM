package io.github.kuucheen.bettergithub.feature.pulls.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.pulls.list.chosen
import io.github.kuucheen.bettergithub.feature.pulls.list.selected
import io.github.kuucheen.bettergithub.feature.pulls.merge.HeadBranch
import io.github.kuucheen.bettergithub.feature.pulls.shared.BranchPicker

private enum class SidePicker { BaseRepo, BaseBranch, HeadRepo, HeadBranch }

/** Where the changes go and where they come from. */
@Composable
internal fun SidePickers(page: NewPullPage, model: NewPullModel) {
    var open by remember { mutableStateOf<SidePicker?>(null) }
    val network = page.base.network
    val head = page.head
    val headRepo = head?.repo ?: page.base.own.repo
    BorderBox {
        SideRow(
            "base",
            page.base.own.repo,
            page.baseBranch,
            network.size > 1,
            { open = SidePicker.BaseRepo },
            { open = SidePicker.BaseBranch },
        )
        Divider()
        SideRow("compare", headRepo, head?.branch, network.size > 1, { open = SidePicker.HeadRepo }, { open = SidePicker.HeadBranch })
    }
    val close = { open = null }
    when (open) {
        SidePicker.BaseRepo -> RepoPanel("Choose a base repository", network, page.base.own.repo, model::chooseBase, close)
        SidePicker.HeadRepo -> RepoPanel(
            "Choose a head repository",
            network,
            headRepo,
            onSelect = { model.chooseHead(PullSide(it.repo, it.defaultBranch ?: "main")) },
            onDismiss = close,
        )
        SidePicker.BaseBranch -> BranchPicker(
            page.base.own.repo,
            page.baseBranch,
            { model.chooseBaseBranch(it) },
            close,
            title = "Choose a base branch",
        )
        SidePicker.HeadBranch ->
            BranchPicker(headRepo, head?.branch, { model.chooseHead(PullSide(headRepo, it)) }, close, title = "Choose a head branch")
        null -> Unit
    }
}

@Composable
private fun SideRow(label: String, repo: RepoId, branch: String?, canChooseRepo: Boolean, onRepo: () -> Unit, onBranch: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(12.dp), Arrangement.spacedBy(12.dp)) {
        Text(
            label,
            Modifier.width(64.dp).padding(top = 10.dp),
            color = PrimerTheme.colors.foreground.muted,
            style = PrimerTheme.typography.bodySmall,
        )
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            if (canChooseRepo) Button("$repo", onRepo, leadingIcon = Octicons.Repo16, trailingIcon = Octicons.TriangleDown16)
            Button(branch ?: "Choose a branch", onBranch, leadingIcon = Octicons.GitBranch16, trailingIcon = Octicons.TriangleDown16)
        }
    }
}

@Composable
private fun RepoPanel(title: String, network: List<NetworkRepo>, selected: RepoId, onSelect: (NetworkRepo) -> Unit, onDismiss: () -> Unit) {
    SelectPanel(
        title = title,
        items = network,
        selected = network.filter { it.repo == selected }.toSet(),
        onApply = { chosen -> chosen.firstOrNull()?.takeIf { it.repo != selected }?.let(onSelect) },
        onDismiss = onDismiss,
        searchText = { "${it.repo}" },
        multiSelect = false,
        placeholder = "Find a repository",
    ) { Text("${it.repo}", maxLines = 1, overflow = TextOverflow.MiddleEllipsis) }
}
