package io.github.kuucheen.bettergithub.app.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.app.appColors
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.widgets.WidgetUpdater
import io.github.kuucheen.bettergithub.feature.widgets.isRepositoryName
import org.koin.compose.koinInject

/** Lets the user choose the repository of a widget, from a list or by typing the name of any other. */
@Composable
fun RepositoryPicker(onChoose: (name: String) -> Unit, onBack: () -> Unit, updater: WidgetUpdater = koinInject()) {
    val known by produceState(emptyList<String>()) { value = updater.repositories() }
    var text by rememberSaveable { mutableStateOf("") }
    val name = text.trim()
    val matches = known.filter { name.lowercase() in it.lowercase() }
    val shown = if (name.isRepositoryName() && matches.none { it.equals(name, ignoreCase = true) }) listOf(name) + matches else matches
    PrimerTheme(appColors()) {
        Column(Modifier.fillMaxSize().background(PrimerTheme.colors.background.default).navigationBarsPadding().imePadding()) {
            TopBar("Choose a repository", onBack = onBack)
            SearchInput(text, { text = it }, Modifier.fillMaxWidth().padding(16.dp), placeholder = "Find a repository or enter owner/name")
            if (shown.isEmpty()) {
                Blankslate("No repositories found", description = "Enter the full name, such as cli/cli.", icon = Octicons.Repo24)
            } else {
                LazyColumn {
                    items(shown, key = { it.lowercase() }) { NavigationRow(it, icon = Octicons.Repo16, onClick = { onChoose(it) }) }
                }
            }
        }
    }
}
