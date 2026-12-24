package io.github.kuucheen.bettergithub.feature.code.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

/** Searches in the text on screen. [current] is the position of the selected match, starting at 0. */
@Composable
fun FindBar(
    query: String,
    onQueryChange: (String) -> Unit,
    matches: Int,
    current: Int,
    onMove: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    val move = { distance: Int -> if (matches > 0) onMove((current + distance + matches) % matches) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(modifier.background(PrimerTheme.colors.background.muted)) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            SearchInput(
                query,
                onQueryChange,
                Modifier.weight(1f).padding(vertical = 8.dp).focusRequester(focus),
                placeholder = "Find in this file",
                onSearch = { move(1) },
            )
            Text(
                if (query.isEmpty()) "" else if (matches == 0) "None" else "${current + 1}/$matches",
                Modifier.padding(horizontal = 8.dp),
                style = PrimerTheme.typography.caption,
                color = PrimerTheme.colors.foreground.muted,
                maxLines = 1,
            )
            IconButton(Octicons.ChevronUp16, "Previous match", { move(-1) }, enabled = matches > 0, iconSize = 16.dp)
            IconButton(Octicons.ChevronDown16, "Next match", { move(1) }, enabled = matches > 0, iconSize = 16.dp)
            IconButton(Octicons.X16, "Close search", onClose, iconSize = 16.dp)
        }
        Divider()
    }
}
