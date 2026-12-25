package io.github.kuucheen.bettergithub.feature.actions.caches

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.actions.api.ActionsApi
import io.github.kuucheen.bettergithub.feature.actions.api.Cache
import io.github.kuucheen.bettergithub.feature.actions.api.CacheOrder
import io.github.kuucheen.bettergithub.feature.actions.api.CacheUsage
import io.github.kuucheen.bettergithub.feature.actions.shared.branchSearch
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** [key] is what the keys of the caches have to start with. */
data class CacheFilter(val order: CacheOrder = CacheOrder.RecentlyUsed, val key: String = "", val branch: String? = null) {
    val isActive: Boolean get() = key.isNotBlank() || branch != null
}

class CachesModel(repo: RepoId, github: GitHubClient) : ScreenModel() {
    private val api = ActionsApi(github, repo)

    private val _filter = MutableStateFlow(CacheFilter())
    val filter: StateFlow<CacheFilter> = _filter.asStateFlow()

    val caches: Pager<Cache> = pager({ it.id }) { cursor ->
        val filter = _filter.value
        api.caches(filter.order, filter.key.trim().ifEmpty { null }, filter.branch, cursor)
    }
    val usage: Loader<CacheUsage> = freshLoader { api.cacheUsage() }

    /** How many gigabytes may be stored. Null for everybody who may not know. */
    val limit: Loader<Int?> = freshLoader {
        try {
            api.cacheLimit().maxCacheSizeGb
        } catch (_: GitHubException) {
            null
        }
    }

    val branches = branchSearch(viewModelScope, repo, github)

    private var typing: Job? = null

    fun show(filter: CacheFilter) {
        typing?.cancel()
        if (filter == _filter.value) return
        _filter.value = filter
        caches.refresh(clear = true)
    }

    fun search(key: String) {
        typing?.cancel()
        _filter.value = _filter.value.copy(key = key)
        typing = viewModelScope.launch {
            delay(300.milliseconds)
            caches.refresh(clear = true)
        }
    }

    fun delete(cache: Cache) {
        val before = caches.state.value.items
        caches.update { shown -> shown.filter { it.id != cache.id } }
        action("cache:${cache.id}", onError = { caches.update { before } }) {
            api.deleteCache(cache.id)
            showMessage("Cache deleted")
            usage.update { CacheUsage(it.activeCachesSizeInBytes - cache.sizeInBytes, it.activeCachesCount - 1) }
        }
    }
}
