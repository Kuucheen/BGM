package io.github.kuucheen.bettergithub.feature.insights.advisories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.feature.insights.shared.Fact
import io.github.kuucheen.bettergithub.feature.insights.shared.FactBox
import io.github.kuucheen.bettergithub.feature.insights.shared.Markdown
import io.github.kuucheen.bettergithub.feature.insights.shared.RepoPage
import io.github.kuucheen.bettergithub.feature.insights.shared.Section
import io.github.kuucheen.bettergithub.core.common.formatDate
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.StateLabel
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.UserLink
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
internal fun AdvisoryScreen(repo: RepoId, ghsaId: String, model: AdvisoryModel = koinViewModel { parametersOf(repo, ghsaId) }) {
    val navigator = LocalNavigator.current
    val canAdminister = rememberRepoHeader(repo)?.canAdminister == true
    val state by model.advisory.state.collectAsStateWithLifecycle()
    var asksToPublish by rememberSaveable { mutableStateOf(false) }
    var asksToClose by rememberSaveable { mutableStateOf(false) }
    ShowMessages(model)
    val menu = state.valueOrNull?.takeIf { canAdminister }?.let {
        advisoryMenu(it, model, onPublish = { asksToPublish = true }, onClose = { asksToClose = true })
    }
    RepoPage(repo, ghsaId, "security/advisories/$ghsaId", navigator::back, menu.orEmpty()) {
        LoadContent(model.advisory) { AdvisoryContent(repo, it, model, canAdminister) }
    }
    if (asksToPublish) {
        ConfirmDialog(
            title = "Publish advisory?",
            text = "Everybody will be able to read it. This can't be undone.",
            confirmText = "Publish advisory",
            onConfirm = { model.changeState(AdvisoryState.Published) },
            onDismiss = { asksToPublish = false },
        )
    }
    if (asksToClose) {
        ConfirmDialog(
            title = "Close advisory?",
            text = "It will be listed with the closed advisories and won't be published.",
            confirmText = "Close advisory",
            onConfirm = { model.changeState(AdvisoryState.Closed) },
            onDismiss = { asksToClose = false },
            danger = true,
        )
    }
}

private fun advisoryMenu(advisory: Advisory, model: AdvisoryModel, onPublish: () -> Unit, onClose: () -> Unit): List<MenuItem> {
    val isOpen = advisory.state == AdvisoryState.Triage || advisory.state == AdvisoryState.Draft
    return listOfNotNull(
        MenuItem(
            "Accept and open as draft", Octicons.Check16,
        ) { model.changeState(AdvisoryState.Draft) }.takeIf { advisory.state == AdvisoryState.Triage },
        MenuItem("Publish advisory", Octicons.Megaphone16, onClick = onPublish).takeIf { advisory.state == AdvisoryState.Draft },
        MenuItem(
            "Request CVE", Octicons.Hash16,
        ) { model.requestCve() }.takeIf { advisory.cveId == null && advisory.state == AdvisoryState.Draft },
        MenuItem("Start a temporary private fork", Octicons.RepoForked16) { model.startFork() }.takeIf { isOpen },
        MenuItem("Close advisory", Octicons.X16, danger = true, startsGroup = true, onClick = onClose).takeIf { isOpen },
    )
}

@Composable
private fun AdvisoryContent(repo: RepoId, advisory: Advisory, model: AdvisoryModel, canComment: Boolean) {
    val navigator = LocalNavigator.current
    val comments by model.comments.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(20.dp)) {
        AdvisoryHeader(advisory)
        advisory.vulnerabilities.orEmpty().forEach { ProductBox(it) }
        advisory.description?.takeIf { it.isNotBlank() }?.let { Markdown(it, repo) }
        (advisory.cvssSeverities?.best ?: advisory.cvss)?.let { CvssBox(it) }
        WeaknessBox(advisory.cwes.orEmpty())
        FactBox(
            "Identifiers",
            listOf(
                Fact("GHSA ID", advisory.ghsaId, monospace = true),
                Fact("CVE ID", advisory.cveId ?: "No known CVE", monospace = advisory.cveId != null),
            ),
        )
        Credits(advisory.creditsDetailed.orEmpty().filter { it.state == "accepted" }) { navigator.navigate(Route.User(it)) }
        comments.valueOrNull.orEmpty().forEach { CommentBox(it, repo) }
        if (canComment) NewComment(repo, model)
    }
}

@Composable
private fun AdvisoryHeader(advisory: Advisory) {
    val background = PrimerTheme.colors.background
    val (person, time) = advisory.origin
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(advisory.summary, style = PrimerTheme.typography.titleLarge)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            StateLabel(
                advisory.state.title, advisory.state.icon().first,
                when (advisory.state) {
                    AdvisoryState.Published -> background.openEmphasis
                    AdvisoryState.Triage -> background.attentionEmphasis
                    AdvisoryState.Draft -> background.draftEmphasis
                    AdvisoryState.Closed, AdvisoryState.Withdrawn -> background.closedEmphasis
                },
            )
            advisory.severity?.let { SeverityLabel(it) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            person?.let { UserLink(it.login, it.avatarUrl) }
            time?.let {
                Text(
                    "${if (advisory.publishedAt != null) "published" else "opened"} this ${it.relativeTime()}",
                    color = PrimerTheme.colors.foreground.muted,
                )
            }
        }
    }
}

@Composable
private fun ProductBox(product: Advisory.Product) {
    FactBox(
        product.`package`?.name ?: "Affected product",
        listOfNotNull(
            Fact("Ecosystem", ecosystemTitle(product.`package`?.ecosystem)),
            Fact("Affected versions", product.vulnerableVersionRange?.ifBlank { null } ?: "Unknown", monospace = true),
            Fact("Patched versions", product.patchedVersions?.ifBlank { null } ?: "None", monospace = true),
            product.vulnerableFunctions.orEmpty().joinToString("\n").ifEmpty { null }?.let { Fact("Functions", it, monospace = true) },
        ),
    )
}

@Composable
private fun Credits(credits: List<Advisory.Credit>, onOpen: (String) -> Unit) {
    if (credits.isEmpty()) return
    Section("Credits") {
        credits.forEach { credit ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(credit.user.avatarUrl, null, size = 28.dp, onClick = { onOpen(credit.user.login) })
                UserLink(credit.user.login, null)
                Text(credit.role, color = PrimerTheme.colors.foreground.muted)
            }
        }
    }
}

@Composable
private fun CommentBox(comment: AdvisoryComment, repo: RepoId) {
    BorderBox(
        header = {
            comment.user?.let { UserLink(it.login, it.avatarUrl) }
            Text(comment.createdAt.formatDate(), style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
        },
    ) { Markdown(comment.body, repo, Modifier.padding(16.dp)) }
}

@Composable
private fun NewComment(repo: RepoId, model: AdvisoryModel) {
    val running by model.running.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    Section("Add a comment") {
        MarkdownEditor(text, { text = it }, repo = repo, minLines = 3)
        Button(
            "Comment", { model.comment(text) { text = "" } }, Modifier.align(Alignment.End),
            variant = ButtonVariant.Primary, enabled = text.isNotBlank(), loading = "comment" in running,
        )
    }
}
