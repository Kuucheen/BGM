package io.github.kuucheen.bettergithub.feature.repo.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoOverviewQuery

/** Where [branch] of a fork comes from. */
internal data class Upstream(val repo: RepoId, val defaultBranch: String, val branch: String)

/** Null unless the repository is a fork and shows a branch, because tags can't be synchronized. */
internal fun upstreamOf(repository: RepoOverviewQuery.Repository, ref: RepoRef?): Upstream? {
    val parent = repository.parent ?: return null
    if (ref?.isTag == true) return null
    val branch = ref?.name ?: repository.defaultBranchRef?.name ?: return null
    return Upstream(RepoId(parent.owner.login, parent.name), parent.defaultBranchRef?.name ?: return null, branch)
}

/** Tells how the shown branch of a fork differs from [upstream], and brings them back together. */
@Composable
internal fun ForkStatusBar(repository: RepoOverviewQuery.Repository, upstream: Upstream, model: RepoModel) {
    val navigator = LocalNavigator.current
    val branch = upstream.branch
    val loader = remember(model, branch) { model.forkStatus(branch, upstream.repo, upstream.defaultBranch) }
    val state by loader.state.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    val status = state.valueOrNull ?: return
    val canWrite = rememberRepoHeader(repository.id())?.canWrite == true
    var asking by remember { mutableStateOf(false) }
    BorderBox(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
            Text(status.describe())
            if (canWrite && (status.ahead > 0 || status.behind > 0)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (status.ahead > 0) {
                        Button(
                            "Contribute",
                            {
                                navigator.navigate(
                                    Route.NewPull(upstream.repo, status.upstreamBranch, "${repository.owner.login}:$branch"),
                                )
                            },
                            size = ButtonSize.Small, leadingIcon = Octicons.GitPullRequest16,
                        )
                    }
                    if (status.behind > 0) {
                        Button(
                            "Sync fork",
                            { if (status.ahead > 0) asking = true else model.syncFork(branch) },
                            size = ButtonSize.Small, leadingIcon = Octicons.Sync16, loading = RepoModel.SYNC in running,
                        )
                    }
                }
            }
        }
    }
    if (asking) {
        SyncDialog(
            status,
            onUpdate = { model.syncFork(branch) },
            onDiscard = { model.discardCommits(branch, status) },
            onDismiss = { asking = false },
        )
    }
}

internal fun ForkStatus.describe(): String {
    val target = "$upstream:$upstreamBranch"
    return when {
        ahead > 0 && behind > 0 -> "This branch is ${plural(ahead, "commit")} ahead of, ${plural(behind, "commit")} behind $target."
        ahead > 0 -> "This branch is ${plural(ahead, "commit")} ahead of $target."
        behind > 0 -> "This branch is ${plural(behind, "commit")} behind $target."
        else -> "This branch is up to date with $target."
    }
}

@Composable
private fun SyncDialog(status: ForkStatus, onUpdate: () -> Unit, onDiscard: () -> Unit, onDismiss: () -> Unit) {
    PrimerDialog(
        title = "Sync fork",
        onDismiss = onDismiss,
        buttons = {
            Button(
                "Discard ${plural(status.ahead, "commit")}",
                {
                    onDismiss()
                    onDiscard()
                },
                variant = ButtonVariant.Danger,
            )
            Button(
                "Update branch",
                {
                    onDismiss()
                    onUpdate()
                },
                variant = ButtonVariant.Primary,
            )
        },
    ) {
        Text(
            "This branch is out-of-date. Update it to keep your ${plural(status.ahead, "commit")} " +
                "and merge ${plural(status.behind, "commit")} from the upstream repository.",
        )
        Text("Discarding makes this branch match the upstream repository. Your ${plural(status.ahead, "commit")} will be removed from it.")
    }
}
