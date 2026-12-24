package io.github.kuucheen.bettergithub.feature.gists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.code.DiffFile
import io.github.kuucheen.bettergithub.core.code.DiffFileOptions
import io.github.kuucheen.bettergithub.core.code.diffFile
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadMoreEffect
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Refreshable

/** The history of a gist. Tapping a revision shows what changed in it. */
@Composable
internal fun GistRevisions(gist: GistDetails, model: GistModel) {
    val state by model.revisions.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    var expanded by rememberSaveable { mutableStateOf(emptySet<String>()) }
    LoadMoreEffect(listState, model.revisions)

    val open = state.items.filter { it.version in expanded }
    val diffs = open.associate { revision -> revision.version to key(revision.version) { diffState(model.diffOf(revision)) } }
    Refreshable(state.refreshing, model.revisions::refresh) {
        LazyColumn(Modifier.fillMaxSize(), listState) {
            state.items.forEachIndexed { index, revision ->
                val isFirst = state.endReached && index == state.items.lastIndex
                item(key = revision.version) {
                    RevisionRow(revision, gist.owner, isFirst, revision.version in expanded) {
                        expanded = if (revision.version in expanded) expanded - revision.version else expanded + revision.version
                    }
                    Divider()
                }
                diffs[revision.version]?.let { diff -> revisionDiff(revision.version, diff) { model.diffOf(revision).refresh() } }
            }
            val error = state.error
            when {
                error != null -> item(key = "error") { ErrorState(error, model.revisions::retry) }
                state.items.isEmpty() -> item(key = "placeholder") { SkeletonList() }
                !state.endReached -> item(key = "more") { LoadingRow() }
            }
        }
    }
}

@Composable
private fun diffState(loader: Loader<List<DiffFile>>): LoadState<List<DiffFile>> {
    val state by loader.state.collectAsStateWithLifecycle()
    return state
}

private fun LazyListScope.revisionDiff(version: String, diff: LoadState<List<DiffFile>>, onRetry: () -> Unit) {
    when (diff) {
        LoadState.Loading -> item(key = "$version/loading") { LoadingRow() }
        is LoadState.Failed -> item(key = "$version/error") {
            Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text(diff.error.message, Modifier.weight(1f), color = PrimerTheme.colors.foreground.muted)
                Button("Try again", onRetry)
            }
        }
        is LoadState.Loaded -> {
            if (diff.value.isEmpty()) {
                item(key = "$version/empty") {
                    Text("No lines changed.", Modifier.padding(16.dp), color = PrimerTheme.colors.foreground.muted)
                }
            }
            diff.value.forEach { diffFile(it, DiffFileOptions()) }
        }
    }
}

@Composable
private fun LoadingRow() {
    Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { Spinner(size = 24.dp) }
}

@Composable
private fun RevisionRow(revision: GistRevision, owner: GistOwner, isFirst: Boolean, expanded: Boolean, onClick: () -> Unit) {
    val colors = PrimerTheme.colors.foreground
    ActionListItem(
        onClick = onClick,
        leading = { Avatar(revision.author?.avatarUrl ?: owner.avatarUrl, null, size = 32.dp) },
        trailing = { Octicon(if (expanded) Octicons.ChevronUp16 else Octicons.ChevronDown16, if (expanded) "Hide changes" else "Show changes", tint = colors.muted) },
    ) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(revision.author?.login ?: owner.login) }
                append(if (isFirst) " created this gist " else " revised this gist ")
                withStyle(SpanStyle(color = colors.muted)) { append(revision.committedAt.relativeTime()) }
            },
        )
        Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(8.dp)) {
            Text(revision.version.take(7), style = PrimerTheme.typography.codeInline, color = colors.muted)
            if (revision.additions > 0) Text("+${formatNumber(revision.additions)}", style = PrimerTheme.typography.codeInline, color = colors.success)
            if (revision.deletions > 0) Text("−${formatNumber(revision.deletions)}", style = PrimerTheme.typography.codeInline, color = colors.danger)
        }
    }
}
