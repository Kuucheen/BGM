package io.github.kuucheen.bettergithub.feature.code.blame

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.code.CodeView
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.common.shortRelativeTime
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.titleText
import io.github.kuucheen.bettergithub.feature.code.shared.Breadcrumbs
import io.github.kuucheen.bettergithub.feature.code.shared.Location
import io.github.kuucheen.bettergithub.feature.code.shared.RefButton
import io.github.kuucheen.bettergithub.feature.code.shared.shortRef
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private val GUTTER_WIDTH = 132.dp
private const val LINE_HEIGHT = 1.6f

@Composable
fun BlameScreen(start: Location, model: BlameModel = koinViewModel { parametersOf(start) }) {
    val navigator = LocalNavigator.current
    var selected by remember { mutableStateOf<BlameRange?>(null) }
    ShowMessages(model)
    Column {
        TopBar(
            title = "Blame ${start.name}",
            subtitle = "${start.repo}",
            onBack = navigator::back,
            actions = {
                IconButton(Octicons.FileCode16, "View file", { navigator.navigate(Route.File(start.repo, start.ref, start.path)) })
                IconButton(Octicons.History16, "History", { navigator.navigate(Route.Commits(start.repo, start.ref, start.path)) })
            },
        )
        LoadContent(model.blame) { blame ->
            Column {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    val location = blame.location
                    RefButton(
                        location.repo,
                        location.ref ?: blame.defaultBranch,
                        { navigator.replace(Route.Blame(location.repo, it, location.path)) },
                    )
                    Breadcrumbs(location, { navigator.navigate(Route.Tree(location.repo, location.ref, it)) }, Modifier.weight(1f))
                }
                AgeLegend()
                Divider()
                CodeView(
                    code = blame.text,
                    fileName = blame.location.name,
                    modifier = Modifier.fillMaxSize(),
                    selectedLines = selected?.let { it.first..it.last },
                    onLineClick = { selected = blame.rangeAt(it) },
                    gutter = { line -> blame.rangeAt(line)?.let { BlameCell(it, line) { selected = it } } },
                )
            }
        }
    }
    selected?.let { range -> BlameSheet(start, range) { selected = null } }
}

/** The colors GitHub uses, from hot for new lines to cold for old ones. */
@Composable
private fun ageColor(age: Int): Color {
    val colors = PrimerTheme.colors
    val color = lerp(colors.border.severeEmphasis, colors.border.accentMuted, (age - 1).coerceIn(0, 9) / 9f)
    // Some colors of the theme are translucent, which would show where the lines of a file overlap.
    return color.compositeOver(colors.background.default)
}

@Composable
private fun AgeLegend() {
    val muted = PrimerTheme.colors.foreground.muted
    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(3.dp), Alignment.CenterVertically) {
        Text("Older", Modifier.padding(end = 4.dp), style = PrimerTheme.typography.caption, color = muted)
        for (age in 10 downTo 1) Box(Modifier.size(8.dp).background(ageColor(age), RoundedCornerShape(2.dp)))
        Text("Newer", Modifier.padding(start = 4.dp), style = PrimerTheme.typography.caption, color = muted)
    }
}

/** What stands in front of a line. Only the first line of a range names the commit. */
@Composable
private fun BlameCell(range: BlameRange, line: Int, onClick: () -> Unit) {
    val color = ageColor(range.age)
    val fontSize by koinInject<AppSettings>().codeFontSize.flow.collectAsStateWithLifecycle()
    Row(
        // Every line is as high as in the CodeView, so that the colors have no gaps.
        Modifier
            .width(GUTTER_WIDTH)
            .height(with(LocalDensity.current) { (fontSize * LINE_HEIGHT).sp.toDp() })
            .clickable(onClickLabel = "Show commit", onClick = onClick)
            // One pixel more than needed, or rounding leaves gaps between the lines.
            .drawBehind { drawRect(color, size = Size(3.dp.toPx(), size.height + 1)) }
            .padding(start = 8.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        if (line != range.first) return@Row
        Avatar(range.author?.avatarUrl, null, size = 14.dp)
        Text(
            range.headline,
            Modifier.weight(1f),
            style = PrimerTheme.typography.caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            range.date.shortRelativeTime(),
            style = PrimerTheme.typography.caption,
            color = PrimerTheme.colors.foreground.muted,
            maxLines = 1,
        )
    }
}

/** The commit behind some lines, with the way further back in time. */
@Composable
private fun BlameSheet(location: Location, range: BlameRange, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    val open = { route: Route ->
        onDismiss()
        navigator.navigate(route)
    }
    BottomSheet(onDismiss, if (range.first == range.last) "Line ${range.first}" else "Lines ${range.first}–${range.last}") {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
            Text(titleText(range.headline), style = PrimerTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(range.author?.avatarUrl, null)
                Text(
                    "${range.author?.displayName ?: "Unknown"} committed ${range.date.relativeTime()}",
                    style = PrimerTheme.typography.bodySmall,
                    color = PrimerTheme.colors.foreground.muted,
                )
            }
        }
        NavigationRow("View commit", Octicons.GitCommit16, { open(Route.Commit(location.repo, range.sha)) }, value = shortRef(range.sha))
        if (range.parent != null) {
            NavigationRow(
                "Blame prior to this change",
                Octicons.Versions16,
                { open(Route.Blame(location.repo, range.parent, location.path)) },
            )
        }
        NavigationRow("View file at this point", Octicons.FileCode16, {
            open(Route.File(location.repo, range.sha, location.path))
        })
    }
}
