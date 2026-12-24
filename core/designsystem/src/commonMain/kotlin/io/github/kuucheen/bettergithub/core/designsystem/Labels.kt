package io.github.kuucheen.bettergithub.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import kotlin.math.max
import kotlin.math.min

enum class LabelVariant { Default, Muted, Accent, Success, Attention, Severe, Danger, Done, Sponsors }

/** An outlined label such as `Public`, `Latest` or `Pre-release`. */
@Composable
fun Label(text: String, modifier: Modifier = Modifier, variant: LabelVariant = LabelVariant.Default) {
    val colors = PrimerTheme.colors
    val (foreground, border) = when (variant) {
        LabelVariant.Default -> colors.foreground.default to colors.border.default
        LabelVariant.Muted -> colors.foreground.muted to colors.border.default
        LabelVariant.Accent -> colors.foreground.accent to colors.border.accentEmphasis
        LabelVariant.Success -> colors.foreground.success to colors.border.successEmphasis
        LabelVariant.Attention -> colors.foreground.attention to colors.border.attentionEmphasis
        LabelVariant.Severe -> colors.foreground.severe to colors.border.severeEmphasis
        LabelVariant.Danger -> colors.foreground.danger to colors.border.dangerEmphasis
        LabelVariant.Done -> colors.foreground.done to colors.border.doneEmphasis
        LabelVariant.Sponsors -> colors.foreground.sponsors to colors.border.sponsorsEmphasis
    }
    Text(
        text = text,
        style = PrimerTheme.typography.caption.copy(fontWeight = FontWeight.Medium),
        color = foreground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.border(1.dp, border, CircleShape).padding(horizontal = 7.dp, vertical = 1.dp),
    )
}

/** The gray pill with a number. */
@Composable
fun CounterLabel(text: String, modifier: Modifier = Modifier, emphasis: Boolean = false) {
    val colors = PrimerTheme.colors
    Text(
        text = text,
        style = PrimerTheme.typography.caption.copy(fontWeight = FontWeight.Medium, lineHeight = 18.sp),
        color = if (emphasis) colors.foreground.onEmphasis else colors.foreground.default,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = modifier
            .background(if (emphasis) colors.component.counterEmphasisBg else colors.component.counterBg, CircleShape)
            .defaultMinSize(minWidth = 20.dp)
            .padding(horizontal = 6.dp),
    )
}

@Composable
fun CounterLabel(count: Int, modifier: Modifier = Modifier, emphasis: Boolean = false) =
    CounterLabel(formatCount(count), modifier, emphasis)

/** States of issues, pull requests, milestones and so on, with GitHub's icon and color for each. */
enum class SubjectState(val title: String) {
    IssueOpen("Open"),
    IssueClosed("Closed"),
    IssueNotPlanned("Closed"),
    IssueDraft("Draft"),
    PullOpen("Open"),
    PullDraft("Draft"),
    PullClosed("Closed"),
    PullMerged("Merged"),
    PullQueued("Queued"),
}

@Immutable
class SubjectStateStyle(val icon: ImageVector, val foreground: Color, val background: Color)

@Composable
fun SubjectState.style(): SubjectStateStyle {
    val fg = PrimerTheme.colors.foreground
    val bg = PrimerTheme.colors.background
    return when (this) {
        SubjectState.IssueOpen -> SubjectStateStyle(Octicons.IssueOpened16, fg.open, bg.openEmphasis)
        SubjectState.IssueClosed -> SubjectStateStyle(Octicons.IssueClosed16, fg.done, bg.doneEmphasis)
        SubjectState.IssueNotPlanned -> SubjectStateStyle(Octicons.Skip16, fg.muted, bg.neutralEmphasis)
        SubjectState.IssueDraft -> SubjectStateStyle(Octicons.IssueDraft16, fg.muted, bg.neutralEmphasis)
        SubjectState.PullOpen -> SubjectStateStyle(Octicons.GitPullRequest16, fg.open, bg.openEmphasis)
        SubjectState.PullDraft -> SubjectStateStyle(Octicons.GitPullRequestDraft16, fg.draft, bg.draftEmphasis)
        SubjectState.PullClosed -> SubjectStateStyle(Octicons.GitPullRequestClosed16, fg.closed, bg.closedEmphasis)
        SubjectState.PullMerged -> SubjectStateStyle(Octicons.GitMerge16, fg.done, bg.doneEmphasis)
        SubjectState.PullQueued -> SubjectStateStyle(Octicons.GitMergeQueue16, fg.attention, bg.attentionEmphasis)
    }
}

/** The filled pill at the top of an issue or pull request. */
@Composable
fun StateLabel(state: SubjectState, modifier: Modifier = Modifier) {
    val style = state.style()
    StateLabel(state.title, style.icon, style.background, modifier)
}

@Composable
fun StateLabel(text: String, icon: ImageVector?, background: Color, modifier: Modifier = Modifier) {
    val color = PrimerTheme.colors.foreground.onEmphasis
    Row(
        modifier = modifier.background(background, CircleShape).padding(horizontal = 12.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Octicon(icon, null, tint = color)
        Text(text, style = PrimerTheme.typography.button, color = color, maxLines = 1)
    }
}

/** The colored icon of an issue or pull request in lists. */
@Composable
fun StateIcon(state: SubjectState, modifier: Modifier = Modifier) {
    val style = state.style()
    Octicon(style.icon, state.title, modifier, tint = style.foreground)
}

/** Colors of a repository label, computed like github.com does so that every [hex] is readable in both modes. */
@Immutable
data class IssueLabelColors(val background: Color, val foreground: Color, val border: Color)

fun issueLabelColors(hex: String, isDark: Boolean): IssueLabelColors {
    val rgb = hex.removePrefix("#").toLongOrNull(16) ?: 0xEDEDED
    val red = (rgb shr 16 and 0xFF).toInt()
    val green = (rgb shr 8 and 0xFF).toInt()
    val blue = (rgb and 0xFF).toInt()
    val perceived = (red * 0.2126f + green * 0.7152f + blue * 0.0722f) / 255f
    val (hue, saturation, lightness) = toHsl(red / 255f, green / 255f, blue / 255f)
    val base = Color(red, green, blue)
    return if (isDark) {
        val lighten = max(0f, 0.6f - perceived)
        val text = Color.hsl(hue, saturation, min(1f, lightness + lighten))
        IssueLabelColors(base.copy(alpha = 0.18f), text, text.copy(alpha = 0.3f))
    } else {
        val borderAlpha = ((perceived - 0.96f) * 100).coerceIn(0f, 1f)
        IssueLabelColors(
            background = base,
            foreground = if (perceived > 0.453f) Color.Black else Color.White,
            border = Color.hsl(hue, saturation, max(0f, lightness - 0.25f), borderAlpha),
        )
    }
}

private fun toHsl(red: Float, green: Float, blue: Float): Triple<Float, Float, Float> {
    val high = maxOf(red, green, blue)
    val low = minOf(red, green, blue)
    val lightness = (high + low) / 2
    val delta = high - low
    if (delta == 0f) return Triple(0f, 0f, lightness)
    val saturation = if (lightness > 0.5f) delta / (2 - high - low) else delta / (high + low)
    val hue = when (high) {
        red -> (green - blue) / delta + if (green < blue) 6 else 0
        green -> (blue - red) / delta + 2
        else -> (red - green) / delta + 4
    }
    return Triple((hue * 60).coerceIn(0f, 360f), saturation.coerceIn(0f, 1f), lightness)
}

/** A repository label in its own color. [hex] has the form `d73a4a`. */
@Composable
fun IssueLabel(name: String, hex: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val isDark = PrimerTheme.colors.isDark
    val colors = remember(hex, isDark) { issueLabelColors(hex, isDark) }
    Text(
        text = name,
        style = PrimerTheme.typography.caption.copy(fontWeight = FontWeight.Medium),
        color = colors.foreground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(CircleShape)
            .background(colors.background)
            .border(1.dp, colors.border, CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** A topic such as `kotlin`, in link colors. */
@Composable
fun TopicTag(name: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text = name,
        style = PrimerTheme.typography.caption.copy(fontWeight = FontWeight.Medium),
        color = PrimerTheme.colors.foreground.accent,
        maxLines = 1,
        modifier = modifier
            .clip(CircleShape)
            .background(PrimerTheme.colors.background.accentMuted)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

/** A branch name on its light blue background. */
@Composable
fun BranchName(name: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Text(
        text = name,
        style = PrimerTheme.typography.codeInline,
        color = PrimerTheme.colors.foreground.link,
        maxLines = 1,
        overflow = TextOverflow.MiddleEllipsis,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(PrimerTheme.colors.background.accentMuted)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
