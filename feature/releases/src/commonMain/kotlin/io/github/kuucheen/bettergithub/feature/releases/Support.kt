package io.github.kuucheen.bettergithub.feature.releases

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.LocalToaster
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.OrderDirection
import io.github.kuucheen.bettergithub.core.network.graphql.type.RefOrder
import io.github.kuucheen.bettergithub.core.network.graphql.type.RefOrderField
import io.github.kuucheen.bettergithub.feature.releases.graphql.RefNamesQuery
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Puts text on the clipboard and says so. */
@Composable
internal fun rememberCopy(): (String) -> Unit {
    // The replacement, LocalClipboard, can't create entries in shared code yet.
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val toaster = LocalToaster.current
    return remember(clipboard, toaster) {
        { text ->
            clipboard.setText(AnnotatedString(text))
            toaster.show("Copied")
        }
    }
}

/** GitHub can sort tags by date, but branches only by name. */
enum class RefKind(internal val prefix: String, internal val order: RefOrder) {
    Branch("refs/heads/", RefOrder(OrderDirection.ASC, RefOrderField.ALPHABETICAL)),
    Tag("refs/tags/", RefOrder(OrderDirection.DESC, RefOrderField.TAG_COMMIT_DATE)),
}

/** Searches the names of branches or tags. */
class RefSearch(private val scope: CoroutineScope, private val repo: RepoId, private val kind: RefKind, private val github: GitHubClient) {
    private val query = MutableStateFlow<String?>(null)
    private val _names = MutableStateFlow<List<String>?>(null)

    /** Null while searching. */
    val names: StateFlow<List<String>?> = _names.asStateFlow()

    fun search(text: String) {
        if (query.value == null) scope.launch { query.collectLatest { if (it != null) load(it) } }
        query.value = text.trim()
    }

    private suspend fun load(text: String) {
        _names.value = null
        delay(250.milliseconds)
        _names.value = try {
            val refs = github.query(RefNamesQuery(repo.owner, repo.name, kind.prefix, text.ifEmpty { null }, kind.order)).repository?.refs
            refs?.nodes.orEmpty().mapNotNull { it?.name }
        } catch (_: GitHubException) {
            emptyList()
        }
    }
}

/** Lets the user pick a branch or tag. With [newText] they can also enter a name that doesn't exist yet. */
@Composable
internal fun RefPanel(
    title: String,
    search: RefSearch,
    selected: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    newText: ((String) -> String)? = null,
) {
    val names by search.names.collectAsStateWithLifecycle()
    val typed = remember { MutableStateFlow("") }
    val query by typed.collectAsStateWithLifecycle()
    LaunchedEffect(search) { search.search("") }
    val existing = names.orEmpty()
    val isNew = newText != null && query.isNotBlank() && names != null && query.trim() !in existing
    SelectPanel(
        title = title,
        items = if (isNew) listOf(query.trim()) + existing else existing,
        selected = setOfNotNull(selected),
        onApply = { onSelect(it.first()) },
        onDismiss = onDismiss,
        searchText = { it },
        multiSelect = false,
        loading = names == null,
        placeholder = if (newText != null) "Find or create a new tag" else "Find a branch or tag",
        onSearch = {
            typed.value = it
            search.search(it)
        },
    ) { name ->
        Text(if (newText != null && name !in existing) newText(name) else name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
    }
}
