package io.github.kuucheen.bettergithub.feature.code.shared

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme

/** The path to [location], starting with the repository. Every folder above it can be tapped. */
@Composable
fun Breadcrumbs(location: Location, onOpenFolder: (path: String) -> Unit, modifier: Modifier = Modifier) {
    val parts = location.path.split('/').filter { it.isNotEmpty() }
    val scroll = rememberScrollState()
    // The end of a long path matters most.
    LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Row(modifier.horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
        Crumb(location.repo.name, isLast = parts.isEmpty()) { onOpenFolder("") }
        parts.forEachIndexed { index, part ->
            Text("/", color = PrimerTheme.colors.foreground.muted)
            Crumb(part, isLast = index == parts.lastIndex) { onOpenFolder(parts.take(index + 1).joinToString("/")) }
        }
    }
}

@Composable
private fun Crumb(name: String, isLast: Boolean, onClick: () -> Unit) {
    val target = if (isLast) Modifier else Modifier.clip(PrimerShape).clickable(role = Role.Button, onClick = onClick)
    Box(target.heightIn(min = 44.dp).padding(horizontal = 4.dp), Alignment.Center) {
        Text(
            name,
            color = if (isLast) PrimerTheme.colors.foreground.default else PrimerTheme.colors.foreground.link,
            fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}
