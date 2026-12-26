package io.github.kuucheen.bettergithub.feature.widgets

import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.data.RecentStore
import io.github.kuucheen.bettergithub.core.network.GitHubException
import kotlin.time.Clock
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.Serializable

@Serializable
private data class OwnRepository(val fullName: String)

/** Loads the content of widgets for the active account and puts it into the [store]. */
class WidgetUpdater(private val accounts: AccountManager, private val recents: RecentStore, private val store: WidgetStore) {
    /** Returns false if some content couldn't be loaded, but may be if somebody tries again. */
    suspend fun update(keys: Set<WidgetKey>): Boolean {
        val account = accounts.state.value.active ?: return true
        val loader = WidgetLoader(accounts.clientFor(account), recents.observe(RecentStore.FAVORITES).value)
        val slots = Semaphore(MAX_AT_ONCE)
        val contents = coroutineScope { keys.map { key -> async { slots.withPermit { key to loader.loadOrExplain(key) } } }.awaitAll() }
        // Nothing of one account may appear in the widgets of another.
        if (accounts.state.value.activeId != account.id) return true
        for ((key, content) in contents) if (content != null) store.put(key, content)
        return contents.all { (_, content) -> content != null }
    }

    /** What people may want to have a widget of: favorites, repositories they visited, and those they work on. As `owner/name`. */
    suspend fun repositories(): List<String> {
        val account = accounts.state.value.active ?: return emptyList()
        val known = recents.observe(RecentStore.FAVORITES).value + recents.observe(RecentStore.REPOSITORIES).value
        val own = try {
            val page = accounts.clientFor(account).getPage<OwnRepository>("/user/repos", null, "sort" to "pushed", perPage = 50)
            page.items.map { it.fullName }
        } catch (_: GitHubException) {
            emptyList()
        }
        return (known + own).distinctBy { it.lowercase() }
    }

    /** Null if there is only a problem for now, such as a missing connection. Then the widget keeps what it has. */
    private suspend fun WidgetLoader.loadOrExplain(key: WidgetKey): WidgetContent? = try {
        load(key)
    } catch (_: GitHubException.Network) {
        null
    } catch (_: GitHubException.Server) {
        null
    } catch (_: GitHubException.RateLimited) {
        null
    } catch (e: GitHubException) {
        WidgetContent(Clock.System.now().epochSeconds, problem = e.message)
    }

    private companion object {
        /** GitHub slows down those who ask for much at the same time. */
        const val MAX_AT_ONCE = 4
    }
}
