package io.github.kuucheen.bettergithub.feature.code.commit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatDateTime
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.BranchName
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.GitSignatureState
import io.github.kuucheen.bettergithub.core.ui.CheckIcon
import io.github.kuucheen.bettergithub.core.ui.CheckState
import io.github.kuucheen.bettergithub.core.ui.DetailRow
import io.github.kuucheen.bettergithub.core.ui.UserLink
import io.github.kuucheen.bettergithub.core.ui.titleText
import io.github.kuucheen.bettergithub.feature.code.history.Person
import io.github.kuucheen.bettergithub.feature.code.shared.rememberCopy
import io.github.kuucheen.bettergithub.feature.code.shared.shortRef

/** Everything about a commit except its changes. */
@Composable
fun CommitHeader(repo: RepoId, commit: CommitDetail, model: CommitModel) {
    val navigator = LocalNavigator.current
    var showingChecks by remember { mutableStateOf(false) }
    val summary = commit.summary
    Column {
        Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
            SelectionContainer { Text(titleText(summary.headline.ifEmpty { "(no message)" }), style = PrimerTheme.typography.titleMedium) }
            if (summary.body.isNotEmpty()) GitHubHtml(commit.bodyHtml, Modifier.fillMaxWidth(), repo = repo, compact = true)
            Authors(commit)
            Origin(commit)
            Hashes(repo, commit)
        }
        summary.checks?.let { state ->
            Divider()
            ActionListItem(
                onClick = { showingChecks = true },
                leading = { CheckIcon(state) },
                trailing = { Octicon(Octicons.ChevronRight16, null, tint = PrimerTheme.colors.foreground.muted) },
            ) { Text(state.sentence(), maxLines = 1) }
        }
        Divider()
        NavigationRow("Browse files at this commit", Octicons.Code16, { navigator.navigate(Route.Tree(repo, summary.sha)) })
        Divider()
    }
    if (showingChecks) ChecksSheet(model.checks) { showingChecks = false }
}

private fun CheckState.sentence() = when (this) {
    CheckState.Success -> "All checks have passed"
    CheckState.Failure -> "Some checks were not successful"
    else -> "Some checks haven't completed yet"
}

@Composable
private fun Authors(commit: CommitDetail) {
    val muted = PrimerTheme.colors.foreground.muted
    val summary = commit.summary
    val committer = commit.committer
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            summary.authors.forEach { PersonLink(it) }
            VerificationLabel(commit.signature)
        }
        val authored = commit.authoredByCommitter || committer == null
        Text(
            if (authored) "committed ${summary.date.relativeTime()}" else "authored ${commit.authoredDate.relativeTime()}",
            style = PrimerTheme.typography.bodySmall,
            color = muted,
        )
        if (!authored) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                PersonLink(committer)
                Text("committed ${summary.date.relativeTime()}", style = PrimerTheme.typography.bodySmall, color = muted)
            }
        }
    }
}

/** A person without an account is only a name. */
@Composable
private fun PersonLink(person: Person) {
    if (person.login != null) {
        UserLink(person.login, person.avatarUrl)
    } else {
        Row(Modifier.heightIn(min = 32.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Avatar(person.avatarUrl, null)
            Text(person.name, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun VerificationLabel(signature: Signature?) {
    if (signature == null || signature.state == GitSignatureState.UNSIGNED) return
    var explaining by remember { mutableStateOf(false) }
    Box(Modifier.heightIn(min = 32.dp).clickable(onClickLabel = "Show signature") { explaining = true }, Alignment.Center) {
        if (signature.isValid) Label("Verified", variant = LabelVariant.Success) else Label("Unverified", variant = LabelVariant.Attention)
    }
    if (explaining) {
        BottomSheet({ explaining = false }, if (signature.isValid) "Verified signature" else "Unverified signature") {
            Text(signature.explanation(), Modifier.padding(16.dp))
            signature.signer?.let { DetailRow("Signed by") { Text(it) } }
            signature.keyId?.let { DetailRow("Key") { SelectionContainer { Text(it, style = PrimerTheme.typography.codeInline) } } }
            signature.verifiedAt?.let { DetailRow("Verified on") { Text(it.formatDateTime()) } }
        }
    }
}

/** The branch and the pull requests that contain the commit. */
@Composable
private fun Origin(commit: CommitDetail) {
    val navigator = LocalNavigator.current
    if (commit.includedIn == null && commit.pulls.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        commit.includedIn?.let { BranchName(it) }
        commit.pulls.forEach { pull ->
            Row(
                Modifier.fillMaxWidth().clickable { navigator.navigate(Route.Pull(pull.repo, pull.number)) }.heightIn(min = 44.dp),
                Arrangement.spacedBy(8.dp),
                Alignment.CenterVertically,
            ) {
                StateIcon(pull.state)
                Text(titleText(pull.title), Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("#${pull.number}", color = PrimerTheme.colors.foreground.muted)
            }
        }
    }
}

@Composable
private fun Hashes(repo: RepoId, commit: CommitDetail) {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val muted = PrimerTheme.colors.foreground.muted
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        if (commit.parents.isNotEmpty()) Text(
            plural(commit.parents.size, "parent"),
            style = PrimerTheme.typography.bodySmall,
            color = muted,
        )
        commit.parents.forEach { parent -> HashLink(parent) { navigator.navigate(Route.Commit(repo, parent)) } }
        Text("commit", style = PrimerTheme.typography.bodySmall, color = muted)
        HashLink(commit.summary.sha) { copy(commit.summary.sha, "the commit hash") }
    }
}

@Composable
private fun HashLink(sha: String, onClick: () -> Unit) {
    Box(Modifier.clickable(onClick = onClick).heightIn(min = 32.dp), Alignment.Center) {
        Text(shortRef(sha), style = PrimerTheme.typography.codeInline, color = PrimerTheme.colors.foreground.link)
    }
}
