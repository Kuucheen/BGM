package io.github.kuucheen.bettergithub.core.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** GitHub's loading ring. */
@Composable
fun Spinner(modifier: Modifier = Modifier, size: Dp = 32.dp, color: Color = PrimerTheme.colors.foreground.muted) {
    val angle by rememberInfiniteTransition().animateFloat(0f, 360f, infiniteRepeatable(tween(1000, easing = LinearEasing)))
    Canvas(modifier.size(size).semantics { contentDescription = "Loading" }) {
        val stroke = Stroke(width = this.size.minDimension / 8, cap = StrokeCap.Round)
        val inset = stroke.width / 2
        val arc = androidx.compose.ui.geometry.Size(this.size.width - stroke.width, this.size.height - stroke.width)
        val offset = androidx.compose.ui.geometry.Offset(inset, inset)
        drawArc(color.copy(alpha = color.alpha * 0.25f), 0f, 360f, false, offset, arc, style = stroke)
        drawArc(color, angle, 90f, false, offset, arc, style = stroke)
    }
}

/** A pulsing placeholder for content that is still loading. */
@Composable
fun SkeletonBox(modifier: Modifier = Modifier, shape: RoundedCornerShape = RoundedCornerShape(4.dp)) {
    val alpha by rememberInfiniteTransition().animateFloat(1f, 0.45f, infiniteRepeatable(tween(900), RepeatMode.Reverse))
    val color = PrimerTheme.colors.component.skeleton
    val visibility = rememberPlaceholderAlpha()
    // Read in the draw phase, so the animation doesn't recompose anything.
    Box(modifier.semantics { contentDescription = "Loading" }.clip(shape).drawBehind { drawRect(color, alpha = alpha * visibility()) })
}

@Composable
fun SkeletonText(modifier: Modifier = Modifier, width: Dp = 160.dp) = SkeletonBox(modifier.width(width).height(12.dp))

/** Placeholder rows for a list. */
@Composable
fun SkeletonList(modifier: Modifier = Modifier, rows: Int = 8, avatar: Boolean = true) {
    val visibility = rememberPlaceholderAlpha()
    // One announcement is enough for all of them.
    Column(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Loading" }) {
        repeat(rows) { row ->
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (avatar) SkeletonBox(Modifier.size(20.dp), CircleShape)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SkeletonText(width = 110.dp)
                    SkeletonBox(Modifier.fillMaxWidth(if (row % 2 == 0) 0.9f else 0.7f).height(14.dp))
                }
            }
            Divider(Modifier.graphicsLayer { alpha = visibility() })
        }
    }
}

enum class BannerVariant { Info, Success, Warning, Critical, Upsell }

/** A message box inside the page. */
@Composable
fun Banner(
    text: String,
    modifier: Modifier = Modifier,
    variant: BannerVariant = BannerVariant.Info,
    title: String? = null,
    icon: ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = PrimerTheme.colors
    val (background, border, foreground) = when (variant) {
        BannerVariant.Info -> Triple(colors.background.accentMuted, colors.border.accentMuted, colors.foreground.accent)
        BannerVariant.Success -> Triple(colors.background.successMuted, colors.border.successMuted, colors.foreground.success)
        BannerVariant.Warning -> Triple(colors.background.attentionMuted, colors.border.attentionMuted, colors.foreground.attention)
        BannerVariant.Critical -> Triple(colors.background.dangerMuted, colors.border.dangerMuted, colors.foreground.danger)
        BannerVariant.Upsell -> Triple(colors.background.doneMuted, colors.border.doneMuted, colors.foreground.done)
    }
    val defaultIcon = when (variant) {
        BannerVariant.Info -> Octicons.Info16
        BannerVariant.Success -> Octicons.CheckCircle16
        BannerVariant.Warning -> Octicons.Alert16
        BannerVariant.Critical -> Octicons.Stop16
        BannerVariant.Upsell -> Octicons.Rocket16
    }
    Row(
        modifier = modifier.fillMaxWidth().clip(PrimerShape).background(background).border(1.dp, border, PrimerShape).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Octicon(icon ?: defaultIcon, null, Modifier.padding(top = 2.dp), tint = foreground)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (title != null) Text(title, style = PrimerTheme.typography.titleSmall)
            Text(text)
            action?.invoke()
        }
    }
}

/** Shown instead of a list that has no entries. */
@Composable
fun Blankslate(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            Octicon(icon, null, tint = PrimerTheme.colors.foreground.muted, size = 32.dp)
            Spacer(Modifier.height(16.dp))
        }
        Text(title, style = PrimerTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (description != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                description,
                modifier = Modifier.widthIn(max = 420.dp),
                color = PrimerTheme.colors.foreground.muted,
                textAlign = TextAlign.Center,
            )
        }
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}

@Immutable
data class ProgressSegment(val fraction: Float, val color: Color)

/** A bar made of colored parts, for language statistics, milestones and task lists. */
@Composable
fun ProgressBar(segments: List<ProgressSegment>, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    Row(modifier.fillMaxWidth().height(height).clip(CircleShape).background(PrimerTheme.colors.component.progressTrack), Arrangement.spacedBy(2.dp)) {
        segments.filter { it.fraction > 0f }.forEach { Box(Modifier.weight(it.fraction).fillMaxHeight().background(it.color)) }
        val rest = 1f - segments.sumOf { it.fraction.toDouble() }.toFloat()
        if (rest > 0.001f) Spacer(Modifier.weight(rest))
    }
}

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier, color: Color = PrimerTheme.colors.background.successEmphasis, height: Dp = 8.dp) =
    ProgressBar(listOf(ProgressSegment(fraction.coerceIn(0f, 1f), color)), modifier, height)

/** Shows short messages at the bottom of the screen. Get the current one with [LocalToaster]. */
class Toaster(private val scope: CoroutineScope) {
    internal val host = SnackbarHostState()

    fun show(message: String) {
        scope.launch {
            host.currentSnackbarData?.dismiss()
            host.showSnackbar(message, duration = if (message.length > LONG_MESSAGE) SnackbarDuration.Long else SnackbarDuration.Short)
        }
    }
}

/** Longer ones, such as errors from GitHub, take more than a glance. */
private const val LONG_MESSAGE = 50

val LocalToaster = staticCompositionLocalOf<Toaster> { error("No Toaster provided") }

@Composable
fun ToastHost(toaster: Toaster, modifier: Modifier = Modifier) {
    SnackbarHost(toaster.host, modifier.imePadding()) { data ->
        val colors = PrimerTheme.colors
        Row(
            modifier = Modifier.padding(16.dp).clip(PrimerShape).background(colors.background.emphasis).padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalContentColor provides colors.foreground.onEmphasis) {
                Octicon(Octicons.Info16, null)
                Text(data.visuals.message)
            }
        }
    }
}
