package io.github.kuucheen.bettergithub.feature.gists

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.code.CodeView
import io.github.kuucheen.bettergithub.core.common.formatBytes
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.ui.LoadContent

/** One file of a gist on the whole screen, with search. */
@Composable
internal fun GistFileScreen(file: GistFile, model: GistModel, onClose: () -> Unit) {
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        TopBar(
            title = file.name,
            subtitle = listOfNotNull(file.language, formatBytes(file.size.toLong())).joinToString(" · "),
            onBack = onClose,
            actions = {
                IconButton(
                    Octicons.Search16,
                    "Find in file",
                    onClick = {
                        searching = !searching
                        query = ""
                    },
                    tint = if (searching) PrimerTheme.colors.foreground.accent else PrimerTheme.colors.foreground.muted,
                )
                FileMenu(file, model, onOpen = null)
            },
        )
        if (searching) {
            SearchInput(query, { query = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), placeholder = "Find in file")
            Divider()
        }
        LoadContent(model.textOf(file), placeholder = { SkeletonList(avatar = false) }) { text ->
            CodeView(text, file.name, Modifier.fillMaxSize(), searchQuery = query)
        }
    }
}
