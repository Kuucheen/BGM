package io.github.kuucheen.bettergithub.feature.pulls.checks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.code.CodeBlock
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.CheckAnnotationLevel
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Everything a check reported: its summary, annotations, and a way to run it again. */
@Composable
fun CheckDetailsSheet(repo: RepoId, check: Check, checks: ChecksModel, canWrite: Boolean, headSha: String?, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    BottomSheet(onDismiss, title = check.name) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
            check.description?.let { Text(it) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                check.detailsUrl?.let { url ->
                    Button("View details on ${check.group.title}", { navigator.openUrl(url) }, trailingIcon = Octicons.LinkExternal16)
                }
                if (canWrite && check.checkRunId != null && !check.isRunning) {
                    Button(
                        "Re-run",
                        onClick = {
                            onDismiss()
                            checks.rerun(check)
                        },
                        leadingIcon = Octicons.Sync16,
                    )
                }
            }
            // Commit statuses have nothing but a description and a link.
            if (check.checkRunId != null) CheckOutput(repo, check.id, headSha)
        }
    }
}

@Composable
private fun CheckOutput(repo: RepoId, checkId: String, headSha: String?) {
    val model = koinViewModel<CheckDetailsModel>(key = checkId) { parametersOf(repo, checkId) }
    val state by model.details.state.collectAsStateWithLifecycle()
    when (val current = state) {
        LoadState.Loading -> SkeletonList(rows = 2, avatar = false)
        is LoadState.Failed -> ErrorState(current.error, model.details::refresh)
        is LoadState.Loaded -> {
            current.value.summaryHtml?.let { GitHubHtml(it, repo = repo) }
            if (current.value.annotations.isNotEmpty()) Annotations(repo, current.value, headSha)
            current.value.textHtml?.let { GitHubHtml(it, repo = repo) }
        }
    }
}

@Composable
private fun Annotations(repo: RepoId, details: CheckDetails, headSha: String?) {
    val navigator = LocalNavigator.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader("Annotations", count = details.annotationCount)
        details.annotations.forEach { annotation ->
            AnnotationCard(annotation) {
                navigator.navigate(Route.File(repo, headSha, annotation.path, annotation.firstLine, annotation.lastLine))
            }
        }
        if (details.annotationCount > details.annotations.size) {
            Text(
                "Only the first ${details.annotations.size} of ${formatNumber(details.annotationCount)} annotations are shown.",
                style = PrimerTheme.typography.bodySmall,
                color = PrimerTheme.colors.foreground.muted,
            )
        }
    }
}

@Composable
private fun AnnotationCard(annotation: CheckAnnotation, onClick: () -> Unit) {
    val colors = PrimerTheme.colors
    val (icon, color) = when (annotation.level) {
        CheckAnnotationLevel.FAILURE -> Octicons.XCircle16 to colors.foreground.danger
        CheckAnnotationLevel.WARNING -> Octicons.Alert16 to colors.foreground.attention
        else -> Octicons.Info16 to colors.foreground.muted
    }
    BorderBox(Modifier.clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), Arrangement.spacedBy(10.dp), Alignment.Top) {
            Octicon(icon, annotation.level?.name?.lowercase(), Modifier.padding(top = 2.dp), tint = color)
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                annotation.title?.ifBlank { null }?.let { Text(it, style = PrimerTheme.typography.titleSmall) }
                Text(annotation.message)
                // Annotations without a real place point at the workflow folder.
                if (annotation.path != ".github") {
                    Text(
                        "${annotation.path}#L${annotation.firstLine}",
                        style = PrimerTheme.typography.codeInline,
                        color = colors.foreground.muted,
                    )
                }
                annotation.details?.ifBlank { null }?.let { CodeBlock(it, null) }
            }
        }
    }
}
