package io.github.kuucheen.bettergithub.feature.repo

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.Cached
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal fun <T, R> Flow<Cached<T>>.mapValue(transform: suspend (T) -> R): Flow<Cached<R>> =
    map { Cached(transform(it.value), it.isFresh) }

/** A button that shows the current choice and opens a list to change it. */
@Composable
internal fun PickerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) =
    Button(text, onClick, modifier, leadingIcon = icon, trailingIcon = Octicons.TriangleDown16, enabled = enabled)
