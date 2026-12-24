package io.github.kuucheen.bettergithub.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/** A profile picture. Organizations, teams and apps are [square], people are round. */
@Composable
fun Avatar(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    square: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val shape = if (square) RoundedCornerShape(if (size > 40.dp) 8.dp else 4.dp) else CircleShape
    AsyncImage(
        model = url,
        contentDescription = contentDescription,
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(PrimerTheme.colors.background.neutralMuted)
            .border(1.dp, PrimerTheme.colors.component.avatarBorder, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    )
}

/** Overlapping avatars, for example of all assignees. */
@Composable
fun AvatarStack(urls: List<String>, modifier: Modifier = Modifier, size: Dp = 20.dp, max: Int = 3) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(-(size / 3))) {
        urls.take(max).forEach { Avatar(it, null, size = size) }
    }
}
