package io.github.kuucheen.bettergithub.feature.settings

import io.github.kuucheen.bettergithub.core.data.Account
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlin.time.Instant
import kotlinx.serialization.Serializable

/** How many requests GitHub still accepts until [reset], given in seconds since 1970. */
@Serializable
internal data class RateLimitUsage(val limit: Int, val remaining: Int, val reset: Long) {
    val resetAt: Instant get() = Instant.fromEpochSeconds(reset)
}

@Serializable
internal data class RateLimits(val core: RateLimitUsage, val graphql: RateLimitUsage? = null, val search: RateLimitUsage? = null)

@Serializable
private data class RateLimitResponse(val resources: RateLimits)

internal class SettingsModel(
    accounts: AccountManager,
    private val cache: ResponseCache,
    private val github: GitHubClient,
) : ScreenModel() {
    val account: Account? = accounts.state.value.active
    val webUrl: String = github.host.webUrl

    val cacheSize: Loader<Long> = freshLoader { cache.size() }

    /** Asking for this doesn't count against the limits. */
    val rateLimits: Loader<RateLimits> = freshLoader { github.get<RateLimitResponse>("/rate_limit").resources }

    fun clearCache() = action(CLEAR_CACHE) {
        cache.clearAll()
        cacheSize.reload()
        showMessage("Stored data deleted")
    }

    companion object {
        const val CLEAR_CACHE = "clear-cache"
    }
}
