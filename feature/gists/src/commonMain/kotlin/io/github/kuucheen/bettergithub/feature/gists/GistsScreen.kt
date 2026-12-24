package io.github.kuucheen.bettergithub.feature.gists

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.kuucheen.bettergithub.core.code.CodeBlock
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun GistsScreen(login: String?, model: GistsModel = koinViewModel { parametersOf(login) }) {
    val navigator = LocalNavigator.current
    val state by model.gists.state.collectAsStateWithLifecycle()
    val filter by model.filter.collectAsStateWithLifecycle()
    ShowMessages(model)
    Column {
        TopBar(
            title = "Gists",
            subtitle = login.takeUnless { model.isMine },
            onBack = navigator::back,
            divider = !model.isMine,
            actions = {
                if (model.isMine) IconButton(Octicons.Plus24, "New gist", { navigator.navigate(Route.EditGist()) })
                val url = model.webUrl
                val menu = listOf(
                    MenuItem("Share", Octicons.ShareAndroid16) { navigator.share(url) },
                    MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(url) },
                )
                ActionMenu(menu) { open -> KebabButton(open) }
            },
        )
        if (model.isMine) {
            UnderlineNav(
                tabs = GistList.entries.map { NavTab(it.title) },
                selectedIndex = filter.list.ordinal,
                onSelect = { model.show(filter.copy(list = GistList.entries[it])) },
            )
        }
        PagedList(
            pager = model.gists,
            key = { it.name },
            header = {
                if (filter.list == GistList.All) item(key = "filters") { GistFilters(filter, state.totalCount, model.isMine, model::show) }
            },
            empty = { NoGists(filter, model.isMine) },
        ) { gist -> GistRow(gist, showUpdate = filter.sort.byUpdate && filter.list == GistList.All) { navigator.navigate(Route.Gist(gist.name)) } }
    }
}

@Composable
private fun GistFilters(filter: GistFilter, count: Int?, isMine: Boolean, onChange: (GistFilter) -> Unit) {
    FilterBar {
        if (isMine) {
            val items = GistVisibility.entries.map { MenuItem(it.title, selected = it == filter.visibility) { onChange(filter.copy(visibility = it)) } }
            ActionMenu(items) { open ->
                val active = filter.visibility != GistVisibility.All
                FilterChip(if (active) filter.visibility.title else "Type", active, open)
            }
        }
        val items = GistSort.entries.map { MenuItem(it.title, selected = it == filter.sort) { onChange(filter.copy(sort = it)) } }
        ActionMenu(items) { open -> FilterChip(filter.sort.title, active = false, open, icon = Octicons.SortDesc16) }
        if (count != null) {
            Text(
                "${formatNumber(count)} ${if (count == 1) "gist" else "gists"}",
                style = PrimerTheme.typography.bodySmall,
                color = PrimerTheme.colors.foreground.muted,
            )
        }
    }
}

@Composable
private fun NoGists(filter: GistFilter, isMine: Boolean) {
    val navigator = LocalNavigator.current
    when {
        filter.list == GistList.Starred ->
            Blankslate("You don't have any starred gists yet", icon = Octicons.Star24, description = "Star gists to find them here again.")
        filter.visibility != GistVisibility.All -> Blankslate("No ${filter.visibility.title.lowercase()} gists", icon = Octicons.CodeSquare24)
        !isMine -> Blankslate("No public gists yet", icon = Octicons.CodeSquare24)
        else -> Blankslate(
            "You don't have any gists yet",
            icon = Octicons.CodeSquare24,
            description = "Instantly share code, notes, and snippets.",
        ) { Button("New gist", { navigator.navigate(Route.EditGist()) }, variant = ButtonVariant.Primary) }
    }
}

@Composable
private fun GistRow(gist: GistSummary, showUpdate: Boolean, onClick: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(gist.owner.avatarUrl, null, size = 24.dp)
            Text(gistHeading(gist.owner.login, gist.title), Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            if (!gist.isPublic) Label("Secret", variant = LabelVariant.Muted)
        }
        if (gist.description != null) {
            Text(gist.description, Modifier.padding(top = 6.dp), style = PrimerTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (gist.preview != null) Preview(gist.preview, Modifier.padding(top = 10.dp), onClick)
        FlowRow(Modifier.padding(top = 10.dp), Arrangement.spacedBy(14.dp), Arrangement.spacedBy(4.dp)) {
            IconText(plural(gist.fileCount, "file"), Octicons.FileCode16)
            if (gist.forks > 0) IconText(formatCount(gist.forks), Octicons.RepoForked16)
            if (gist.comments > 0) IconText(formatCount(gist.comments), Octicons.Comment16)
            if (gist.stars > 0) IconText(formatCount(gist.stars), Octicons.Star16)
            Text(
                if (showUpdate) "Last active ${gist.updatedAt.relativeTime()}" else "Created ${gist.createdAt.relativeTime()}",
                style = PrimerTheme.typography.caption,
                color = muted,
            )
        }
    }
}

/** `octocat / hello.kt` with the file name in bold. */
@Composable
internal fun gistHeading(owner: String, title: String) = buildAnnotatedString {
    withStyle(SpanStyle(color = PrimerTheme.colors.foreground.link)) {
        append(owner)
        withStyle(SpanStyle(color = PrimerTheme.colors.foreground.muted)) { append(" / ") }
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(title) }
    }
}

@Composable
private fun Preview(preview: GistPreview, modifier: Modifier, onClick: () -> Unit) {
    val frame = modifier.fillMaxWidth().clip(PrimerShape).border(1.dp, PrimerTheme.colors.border.default, PrimerShape)
    when {
        preview.imageUrl != null -> AsyncImage(
            model = preview.imageUrl,
            contentDescription = null,
            modifier = frame.background(PrimerTheme.colors.background.muted).heightIn(min = 80.dp, max = 180.dp),
            contentScale = ContentScale.Fit,
        )
        preview.code.isNotBlank() -> Box(frame) {
            CodeBlock(preview.code, preview.language)
            // Code scrolls sideways and would swallow taps meant for the row.
            Box(Modifier.matchParentSize().clickable(onClick = onClick))
        }
    }
}
