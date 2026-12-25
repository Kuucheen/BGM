package io.github.kuucheen.bettergithub.feature.pulls.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.code.DiffStat
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.conversation.EventText
import io.github.kuucheen.bettergithub.core.conversation.LabelUi
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubjectRow
import io.github.kuucheen.bettergithub.core.conversation.SubjectHeader
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.BranchName
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.feature.pulls.shared.rememberCopy

/** Title, state, branches and size of a pull request. */
@Composable
fun PullHeader(pull: PullDetail, onLabelClick: (LabelUi) -> Unit, onOpenFiles: () -> Unit) {
    Column {
        val merged = pull.state == SubjectState.PullMerged && pull.mergedBy != null
        SubjectHeader(
            title = pull.title,
            number = pull.number,
            state = pull.state,
            author = if (merged) pull.mergedBy!! else pull.body.author,
            createdAt = pull.mergedAt?.takeIf { merged } ?: pull.body.createdAt,
            description = listOf(EventText.Plain("${if (merged) "merged" else "wants to merge"} ${plural(pull.commits, "commit")}")),
            labels = pull.metadata.labels,
            onLabelClick = onLabelClick,
            badges = {
                Row(
                    Modifier.clip(PrimerShape).clickable(onClickLabel = "Show changed files", onClick = onOpenFiles).heightIn(min = 32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { DiffStat(pull.additions, pull.deletions) }
            },
        )
        Branches(pull, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
    }
}

/** `trunk ← octocat:patch-1`. Both can be opened and copied. */
@Composable
private fun Branches(pull: PullDetail, modifier: Modifier) {
    FlowRow(modifier, Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        BranchChip(pull.baseBranch, pull.repo, pull.baseBranch)
        Octicon(Octicons.ArrowLeft16, "from", tint = PrimerTheme.colors.foreground.muted)
        BranchChip(pull.headLabel, pull.head.repo, pull.head.branch)
    }
}

@Composable
private fun BranchChip(label: String, repo: RepoId?, branch: String) {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val items = listOfNotNull(
        MenuItem("Copy branch name", Octicons.Copy16) { copy(branch, "the branch name") },
        repo?.let { MenuItem("Browse files", Octicons.Code16) { navigator.navigate(Route.Tree(it, branch)) } },
    )
    ActionMenu(items) { open -> BranchName(label, onClick = open) }
}

/** The other pull requests this one builds on, or that build on it. */
@Composable
fun StackSection(pull: PullDetail, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val position = pull.stack.indexOfFirst { it.id == pull.id } + 1
    BorderBox(modifier) {
        ActionListItem(
            "Stack",
            description = "This pull request is $position of ${pull.stack.size}",
            icon = Octicons.Stack16,
            onClick = { expanded = !expanded },
            trailing = {
                Octicon(if (expanded) Octicons.ChevronUp16 else Octicons.ChevronDown16, null, tint = PrimerTheme.colors.foreground.muted)
            },
        )
        if (expanded) {
            // The lowest one is merged first and stands at the bottom, like in a pile.
            pull.stack.asReversed().forEach { entry ->
                Divider()
                LinkedSubjectRow(
                    entry,
                    pull.repo,
                    Modifier.padding(horizontal = 12.dp),
                    trailing = if (entry.id == pull.id) { { Label("Current") } } else null,
                )
            }
        }
    }
}
