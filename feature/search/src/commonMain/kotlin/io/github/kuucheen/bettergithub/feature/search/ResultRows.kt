package io.github.kuucheen.bettergithub.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.RepoRow
import io.github.kuucheen.bettergithub.core.ui.SubjectRow
import io.github.kuucheen.bettergithub.core.ui.UserRow
import io.github.kuucheen.bettergithub.feature.search.results.CodeResult
import io.github.kuucheen.bettergithub.feature.search.results.CommitResult
import io.github.kuucheen.bettergithub.feature.search.results.ConversationResult
import io.github.kuucheen.bettergithub.feature.search.results.DiscussionResult
import io.github.kuucheen.bettergithub.feature.search.results.FragmentLine
import io.github.kuucheen.bettergithub.feature.search.results.HighlightedText
import io.github.kuucheen.bettergithub.feature.search.results.PersonResult
import io.github.kuucheen.bettergithub.feature.search.results.RepositoryResult
import io.github.kuucheen.bettergithub.feature.search.results.SearchResult
import io.github.kuucheen.bettergithub.feature.search.results.StarringModel
import io.github.kuucheen.bettergithub.feature.search.results.TopicResult
import io.github.kuucheen.bettergithub.feature.search.results.toLines

@Composable
fun ResultRow(result: SearchResult, model: SearchModel) = when (result) {
    is RepositoryResult -> RepositoryRow(result, model)
    is CodeResult -> CodeCard(result, model, Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
    is ConversationResult -> ConversationRow(result)
    is DiscussionResult -> DiscussionRow(result)
    is PersonResult -> PersonRow(result)
    is CommitResult -> CommitRow(result)
    is TopicResult -> TopicRow(result)
}

@Composable
fun RepositoryRow(repository: RepositoryResult, model: StarringModel) {
    RepoRow(repository.summary) {
        IconButton(
            if (repository.isStarred) Octicons.StarFill16 else Octicons.Star16,
            if (repository.isStarred) "Unstar ${repository.summary.repo}" else "Star ${repository.summary.repo}",
            onClick = { model.toggleStar(repository) },
            modifier = Modifier.offset(x = 12.dp),
            tint = if (repository.isStarred) PrimerTheme.colors.foreground.attention else PrimerTheme.colors.foreground.muted,
            iconSize = 16.dp,
        )
    }
}

@Composable
fun ConversationRow(result: ConversationResult) {
    val navigator = LocalNavigator.current
    val subject = result.summary
    val open = { navigator.navigate(if (result.isPull) Route.Pull(subject.repo, subject.number) else Route.Issue(subject.repo, subject.number)) }
    Column {
        SubjectRow(subject, open, showRepo = true)
        result.match?.let { MatchText(it, Modifier.fillMaxWidth().clickable(onClick = open).padding(start = 44.dp, end = 16.dp, bottom = 12.dp)) }
    }
}

@Composable
private fun DiscussionRow(result: DiscussionResult) {
    val navigator = LocalNavigator.current
    val colors = PrimerTheme.colors.foreground
    ActionListItem(
        onClick = { navigator.navigate(Route.Discussion(result.repo, result.number)) },
        leading = {
            Octicon(
                if (result.isAnswered) Octicons.CheckCircleFill16 else Octicons.CommentDiscussion16,
                if (result.isAnswered) "Answered" else null,
                Modifier.padding(top = 2.dp),
                tint = if (result.isAnswered) colors.success else colors.muted,
            )
        },
        verticalAlignment = Alignment.Top,
    ) {
        Text("${result.repo} #${result.number}", style = PrimerTheme.typography.caption, color = colors.muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        Text(result.title, style = PrimerTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(result.subtitle, Modifier.weight(1f), style = PrimerTheme.typography.caption, color = colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (result.commentCount > 0) IconText(formatCount(result.commentCount), Octicons.Comment16)
        }
        result.match?.let { MatchText(it, Modifier.padding(top = 8.dp)) }
    }
}

@Composable
private fun PersonRow(result: PersonResult) {
    Column {
        UserRow(result.user)
        if (!result.location.isNullOrBlank()) IconText(result.location, Octicons.Location16, Modifier.padding(start = 68.dp, end = 16.dp, bottom = 12.dp))
    }
}

@Composable
private fun CommitRow(commit: CommitResult) {
    val navigator = LocalNavigator.current
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        onClick = { navigator.navigate(Route.Commit(commit.repo, commit.sha)) },
        leading = { Avatar(commit.avatarUrl, null, size = 24.dp) },
        verticalAlignment = Alignment.Top,
    ) {
        Text("${commit.repo}", style = PrimerTheme.typography.caption, color = muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        Text(commit.title, style = PrimerTheme.typography.titleSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text("${commit.author} committed ${commit.date.relativeTime()}", Modifier.weight(1f), style = PrimerTheme.typography.caption, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(commit.sha.take(7), style = PrimerTheme.typography.codeInline, color = muted)
        }
    }
}

@Composable
fun TopicRow(topic: TopicResult) {
    val navigator = LocalNavigator.current
    ActionListItem(
        onClick = { navigator.navigate(Route.Topic(topic.name)) },
        leading = { Octicon(Octicons.Hash16, null, Modifier.padding(top = 2.dp), tint = PrimerTheme.colors.foreground.muted) },
        verticalAlignment = Alignment.Top,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(topic.title, Modifier.weight(1f, fill = false), style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (topic.isFeatured) Label("Featured", variant = LabelVariant.Accent)
        }
        if (!topic.description.isNullOrBlank()) {
            Text(topic.description, style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MatchText(match: HighlightedText, modifier: Modifier) {
    Text(
        highlighted(match.text, match.highlights),
        modifier,
        style = PrimerTheme.typography.bodySmall,
        color = PrimerTheme.colors.foreground.muted,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A file with the lines that match, as on github.com. */
@Composable
private fun CodeCard(result: CodeResult, model: SearchModel, modifier: Modifier) {
    val navigator = LocalNavigator.current
    val firstLines by model.firstLines.collectAsStateWithLifecycle()
    LaunchedEffect(result.key) { model.locate(result) }
    fun open(line: Int?) = navigator.navigate(Route.File(result.repo, result.sha, result.path, line))
    BorderBox(modifier) {
        ActionListItem(onClick = { open(line = null) }, leading = { Avatar(result.ownerAvatarUrl, null, size = 24.dp, square = true) }) {
            Text("${result.repo}", style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            Text(result.path, style = PrimerTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.StartEllipsis)
        }
        result.fragments.forEachIndexed { index, fragment ->
            val lines = remember(fragment) { fragment.toLines() }
            val firstLine = firstLines[result.key]?.getOrNull(index)
            Divider()
            CodeLines(lines, firstLine) { open(firstLine?.plus(lines.firstOrNull { it.highlights.isNotEmpty() }?.offset ?: 0)) }
        }
    }
}

/** Without a [firstLine] there are no line numbers, because they aren't known yet or the file has changed. */
@Composable
private fun CodeLines(lines: List<FragmentLine>, firstLine: Int?, onClick: () -> Unit) {
    val style = PrimerTheme.typography.codeBlock
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp)) {
        Text(
            lines.joinToString("\n") { if (firstLine != null) "${firstLine + it.offset}" else "" },
            Modifier.widthIn(min = 44.dp).padding(start = 12.dp, end = 12.dp),
            style = style,
            color = PrimerTheme.colors.foreground.muted,
            textAlign = TextAlign.End,
        )
        Column(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(end = 12.dp)) {
            lines.forEach { Text(highlighted(it.text, it.highlights), style = style, softWrap = false, maxLines = 1) }
        }
    }
}

@Composable
private fun highlighted(text: String, highlights: List<IntRange>): AnnotatedString {
    val style = SpanStyle(PrimerTheme.colors.foreground.default, fontWeight = FontWeight.SemiBold, background = PrimerTheme.colors.background.attentionMuted)
    return remember(text, highlights, style) {
        buildAnnotatedString {
            append(text)
            highlights.forEach { addStyle(style, it.first.coerceIn(0, text.length), (it.last + 1).coerceIn(0, text.length)) }
        }
    }
}

/** A remark that ends with a link to the website. */
@Composable
fun ExternalNote(text: String, link: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val linkStyle = TextLinkStyles(SpanStyle(PrimerTheme.colors.foreground.link))
    Text(
        buildAnnotatedString {
            append("$text ")
            withLink(LinkAnnotation.Clickable("website", linkStyle) { onClick() }) { append(link) }
        },
        modifier,
        style = PrimerTheme.typography.caption,
        color = PrimerTheme.colors.foreground.muted,
    )
}
