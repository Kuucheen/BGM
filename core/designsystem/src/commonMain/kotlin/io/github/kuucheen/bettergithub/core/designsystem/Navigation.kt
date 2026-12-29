package io.github.kuucheen.bettergithub.core.designsystem

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

/**
 * The bar at the top of every screen. [subtitle] is the small line above the title, usually `owner/repository`.
 * It handles the status bar inset itself.
 */
@Composable
fun TopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    onTitleClick: (() -> Unit)? = null,
    divider: Boolean = true,
    navigationIcon: ImageVector = Octicons.ArrowLeft24,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = PrimerTheme.colors
    Column(modifier.fillMaxWidth().background(colors.component.headerBg).windowInsetsPadding(WindowInsets.statusBars)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) IconButton(navigationIcon, "Back", onBack, tint = colors.foreground.default)
            Column(
                Modifier.weight(1f)
                    .then(if (onTitleClick != null) Modifier.clip(PrimerShape).clickable(onClick = onTitleClick) else Modifier)
                    .heightIn(min = 44.dp)
                    .padding(start = if (onBack == null) 12.dp else 4.dp, end = 4.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = PrimerTheme.typography.caption,
                        color = colors.foreground.muted,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                    )
                }
                Text(
                    title,
                    style = if (onBack == null && subtitle == null) PrimerTheme.typography.titleMedium else PrimerTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
            }
            actions()
        }
        if (divider) Divider(color = colors.border.default)
    }
}

@Immutable
data class NavTab(val title: String, val icon: ImageVector? = null, val count: Int? = null)

/** Primer's `UnderlineNav`: scrollable tabs with GitHub's orange underline. */
@Composable
fun UnderlineNav(
    tabs: List<NavTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    background: Color = PrimerTheme.colors.component.headerBg,
    scroll: ScrollState = rememberScrollState(),
    animateScroll: Boolean = true,
) {
    val colors = PrimerTheme.colors
    val isRightToLeft = LocalLayoutDirection.current == LayoutDirection.Rtl
    var selectedPlace by remember(selectedIndex) { mutableStateOf<IntRange?>(null) }
    var revealed by rememberSaveable { mutableStateOf<IntArray?>(null) }
    val inset = with(LocalDensity.current) { 8.dp.roundToPx() }
    LaunchedEffect(selectedPlace, scroll.viewportSize, inset) {
        // Not `bringIntoView`, which would also scroll the page these tabs are part of.
        val place = selectedPlace ?: return@LaunchedEffect
        val start = place.first + inset
        val end = place.last + inset
        val width = scroll.viewportSize
        if (width <= 0) return@LaunchedEffect
        // On Back the row may have been scrolled away from the selection deliberately.
        val bounds = intArrayOf(selectedIndex, start, end, width)
        if (revealed.contentEquals(bounds)) return@LaunchedEffect
        revealed = bounds
        if (start >= scroll.value && end <= scroll.value + width) return@LaunchedEffect
        if (animateScroll) {
            scroll.animateScrollTo((start + end - width) / 2)
        } else {
            // Keep the tab under the finger. Only expose the part clipped by the edge.
            scroll.scrollTo(if (start < scroll.value) start else end - width)
        }
    }
    Column(modifier.fillMaxWidth().background(background)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 8.dp)) {
            tabs.forEachIndexed { index, tab ->
                val selected = index == selectedIndex
                Column(
                    modifier = Modifier
                        .onPlaced { if (selected) selectedPlace = it.placeFromStart(isRightToLeft) }
                        .width(IntrinsicSize.Max)
                        .clickable(role = Role.Tab) { onSelect(index) }
                        .semantics { this.selected = selected },
                ) {
                    Row(
                        modifier = Modifier.heightIn(min = 44.dp).padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (tab.icon != null) Octicon(tab.icon, null, tint = colors.foreground.muted)
                        Text(
                            tab.title,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                        )
                        if (tab.count != null && tab.count > 0) CounterLabel(tab.count)
                    }
                    Box(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp).height(2.dp).background(
                            if (selected) colors.component.underlineNavActive else Color.Transparent,
                            RoundedCornerShape(1.dp),
                        ),
                    )
                }
            }
        }
        Divider(color = colors.border.default)
    }
}

/** Scrolling is measured from the start of the row, which is on the right in languages written from right to left. */
private fun LayoutCoordinates.placeFromStart(isRightToLeft: Boolean): IntRange {
    val left = positionInParent().x.toInt()
    val start = if (isRightToLeft) (parentLayoutCoordinates?.size?.width ?: 0) - left - size.width else left
    return start..start + size.width
}

/** Primer's `SegmentedControl`, for switching between a few views of the same data. */
@Composable
fun SegmentedControl(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = PrimerTheme.colors
    Row(
        modifier = modifier
            .clip(PrimerShape)
            .background(colors.control.track)
            .border(1.dp, colors.control.trackBorder, PrimerShape)
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, option ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .clip(PrimerShape)
                    .then(
                        if (selected) {
                            Modifier.background(colors.control.knob).border(1.dp, colors.control.knobBorder, PrimerShape)
                        } else {
                            Modifier
                        },
                    )
                    .clickable(role = Role.Tab) { onSelect(index) }
                    .semantics { this.selected = selected }
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    option,
                    style = PrimerTheme.typography.button,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

/** A filter button for the row above lists: `Label ▾`, highlighted while a value is chosen. */
@Composable
fun FilterChip(text: String, active: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, dropdown: Boolean = true) {
    val colors = PrimerTheme.colors
    val foreground = if (active) colors.foreground.accent else colors.foreground.default
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(PrimerShape)
            .background(if (active) colors.background.accentMuted else colors.button.defaultBg)
            .border(1.dp, if (active) colors.border.accentMuted else colors.button.defaultBorder, PrimerShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { if (active) selected = true }
            .heightIn(min = 34.dp)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides foreground) {
            if (icon != null) Octicon(icon, null, size = 14.dp)
            Text(text, style = PrimerTheme.typography.button, maxLines = 1)
            if (dropdown) Octicon(Octicons.TriangleDown16, null, size = 14.dp)
        }
    }
}

/** The scrollable row that holds [FilterChip]s. */
@Composable
fun FilterBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
