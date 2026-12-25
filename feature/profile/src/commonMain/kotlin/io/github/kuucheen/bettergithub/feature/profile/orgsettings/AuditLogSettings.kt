package io.github.kuucheen.bettergithub.feature.profile.orgsettings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.profile.repos.TYPING_DELAY
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Something that was done in an organization. Times are milliseconds. */
@Serializable
data class AuditEntry(
    @SerialName("@timestamp") val timestamp: Long = 0,
    @SerialName("_document_id") val documentId: String = "",
    val action: String = "",
    val actor: String? = null,
    val user: String? = null,
    val repo: String? = null,
) {
    val time: Instant get() = Instant.fromEpochMilliseconds(timestamp)

    val key: String get() = documentId.ifEmpty { "$timestamp $action $actor" }

    /** Who did it, and to whom or what. */
    val people: String get() = listOfNotNull(actor, user?.takeIf { it != actor }?.let { "→ $it" }, repo?.let { "in $it" }).joinToString(" ")
}

class AuditLogModel(private val org: String, private val github: GitHubClient) : ScreenModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val entries: Pager<AuditEntry> = pager(AuditEntry::key) { cursor ->
        // Typing on cancels this, so GitHub is only asked when somebody pauses.
        if (cursor == null && query.value.isNotBlank()) delay(TYPING_DELAY)
        try {
            github.getPage("/orgs/$org/audit-log", cursor, "phrase" to query.value.trim().ifEmpty { null })
        } catch (_: GitHubException.NotFound) {
            // The same answer as for unknown organizations, but this screen is only offered for existing ones.
            throw GitHubException.NotFound("Apps can only read the audit log with GitHub Enterprise Cloud. Without it you can see it on the web.")
        }
    }

    fun search(text: String) {
        _query.value = text
        entries.refresh(clear = true)
    }
}

@Composable
internal fun AuditLogSettings(org: String, model: AuditLogModel = koinViewModel { parametersOf(org) }) {
    val query by model.query.collectAsStateWithLifecycle()
    val navigator = LocalNavigator.current
    OrgSettingsPage(org, OrgSettingsSection.AuditLog, model) {
        SearchInput(query, model::search, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), placeholder = "actor:octocat action:repo")
        Divider()
        PagedList(
            pager = model.entries,
            key = { it.key },
            empty = { Blankslate("No events found", icon = Octicons.Log24) },
        ) { entry ->
            ActionListItem(
                entry.action,
                description = listOf(entry.people, entry.time.relativeTime()).filter { it.isNotEmpty() }.joinToString(" · "),
                icon = Octicons.Log16,
                onClick = entry.actor?.let { { navigator.navigate(Route.User(it)) } },
            )
        }
    }
}
