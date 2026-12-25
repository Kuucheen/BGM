package io.github.kuucheen.bettergithub.feature.projects.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.LocalToaster
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

/** Lets the back gesture close a page that is part of a screen. */
@Composable
internal fun OnBack(enabled: Boolean = true, onBack: () -> Unit) {
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = enabled, onBackCompleted = onBack)
}

/** Returns a function that copies a text and then shows a message. */
@Suppress("DEPRECATION") // Its replacement has no way yet to create an entry in shared code.
@Composable
internal fun rememberCopy(): (text: String, message: String) -> Unit {
    val clipboard = LocalClipboardManager.current
    val toaster = LocalToaster.current
    return remember(clipboard, toaster) {
        { text, message ->
            clipboard.setText(AnnotatedString(text))
            toaster.show(message)
        }
    }
}

/** A form that takes the place of the screen it belongs to, for input that is too long for a sheet. */
@Composable
internal fun FormPage(
    title: String,
    submitText: String,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
    canSubmit: Boolean = true,
    submitting: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    OnBack(onBack = onClose)
    Column(Modifier.fillMaxSize()) {
        TopBar(title, onBack = onClose, navigationIcon = Octicons.X24) {
            Button(submitText, onSubmit, Modifier.padding(end = 12.dp), ButtonVariant.Primary, enabled = canSubmit, loading = submitting)
        }
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f).imePadding().verticalScroll(
                rememberScrollState(),
            ).navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            content = content,
        )
    }
}

/** What GitHub found, and whether it is still looking. */
internal class SearchResults<T>(val items: List<T>, val loading: Boolean, val error: String?)

/** Searches whenever the user pauses typing [query]. */
@Composable
internal fun <T> rememberSearch(query: String, vararg keys: Any?, search: suspend GitHubClient.(String) -> List<T>): SearchResults<T> {
    val github = koinInject<GitHubClient>()
    var results by remember(*keys) { mutableStateOf(SearchResults<T>(emptyList(), loading = true, error = null)) }
    LaunchedEffect(query, *keys) {
        results = SearchResults(results.items, loading = true, error = null)
        if (query.isNotEmpty()) delay(TYPING_PAUSE_MILLIS)
        results = try {
            SearchResults(github.search(query.trim()), loading = false, error = null)
        } catch (e: GitHubException) {
            SearchResults(emptyList(), loading = false, error = e.message)
        }
    }
    return results
}

private const val TYPING_PAUSE_MILLIS = 250L
