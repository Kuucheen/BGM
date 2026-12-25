package io.github.kuucheen.bettergithub.feature.insights.alerts

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.serializer

/** The request that closes an alert for a [reason], or opens it again when that is null. */
internal fun AlertKind.stateChange(reason: ClosingReason?, comment: String = ""): JsonObject =
    if (reason == null) {
        jsonBody("state" to "open")
    } else {
        jsonBody("state" to closedState, reasonField to reason.value, commentField to comment.trim().ifEmpty { null })
    }

/** All alerts of one [kind], shared by the list and the pages of the alerts, so that both show changes at once. */
internal class AlertsModel(private val repo: RepoId, private val kind: AlertKind, private val github: GitHubClient) : ScreenModel() {
    private val path = "/repos/$repo/${kind.path}/alerts"
    private val details = mutableMapOf<Int, Loader<Alert>>()
    private val locations = mutableMapOf<Int, Loader<List<SecretLocation>>>()

    private val _filter = MutableStateFlow(AlertFilter())
    val filter: StateFlow<AlertFilter> = _filter.asStateFlow()

    val alerts: Pager<Alert> = pager(Alert::number) { cursor ->
        when (kind) {
            AlertKind.Dependabot -> page<DependabotAlert>(cursor)
            AlertKind.CodeScanning -> page<CodeScanningAlert>(cursor)
            AlertKind.SecretScanning -> page<SecretScanningAlert>(cursor)
        }
    }

    fun setFilter(filter: AlertFilter) {
        if (filter == _filter.value) return
        _filter.value = filter
        alerts.refresh(clear = true)
    }

    fun alert(number: Int): Loader<Alert> = details.getOrPut(number) {
        loader {
            when (kind) {
                AlertKind.Dependabot -> github.cachedGet<DependabotAlert>("$path/$number").widened()
                AlertKind.CodeScanning -> github.cachedGet<CodeScanningAlert>("$path/$number").widened()
                AlertKind.SecretScanning -> github.cachedGet<SecretScanningAlert>("$path/$number", "hide_secret" to true).widened()
            }
        }
    }

    fun locations(number: Int): Loader<List<SecretLocation>> = locations.getOrPut(number) {
        freshLoader { github.get("$path/$number/locations", "per_page" to 50) }
    }

    fun close(number: Int, reason: ClosingReason, comment: String) =
        change(number, kind.stateChange(reason, comment), "Alert closed")

    fun reopen(number: Int) = change(number, kind.stateChange(null), "Alert reopened")

    private fun change(number: Int, body: JsonObject, done: String) = action("alert") {
        val wasOpen = alert(number).state.value.valueOrNull?.isOpen
        val changed: Alert = when (kind) {
            AlertKind.Dependabot -> github.patch<DependabotAlert>("$path/$number", body)
            AlertKind.CodeScanning -> github.patch<CodeScanningAlert>("$path/$number", body)
            AlertKind.SecretScanning -> github.patch<SecretScanningAlert>("$path/$number", body)
        }
        alert(number).update { changed }
        // The list shows either open or closed alerts, and this one just moved to the other.
        alerts.update { list -> list.filterNot { it.number == number && it.isOpen != changed.isOpen } }
        // Organizations can demand that somebody else approves this first.
        showMessage(if (changed.isOpen == wasOpen) "GitHub didn't change the alert. Your organization may have to approve it." else done)
    }

    private suspend inline fun <reified T : Alert> page(cursor: String?): Page<Alert> = page(serializer<T>(), cursor)

    private suspend fun <T : Alert> page(serializer: KSerializer<T>, cursor: String?): Page<Alert> =
        github.getPage(serializer, path, cursor, filter.value.parameters(kind), null, PAGE_SIZE).map { it }

    private fun Flow<Cached<out Alert>>.widened(): Flow<Cached<Alert>> = map { Cached(it.value, it.isFresh) }

    private companion object {
        const val PAGE_SIZE = 30
    }
}
