package io.github.kuucheen.bettergithub.core.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.http.HttpMethod
import kotlin.coroutines.cancellation.CancellationException

internal expect fun platformHttpClient(configure: HttpClientConfig<*>.() -> Unit): HttpClient

fun createHttpClient(): HttpClient = platformHttpClient { configureForGitHub() }

internal fun HttpClientConfig<*>.configureForGitHub() {
    followRedirects = true
    install(UserAgent) { agent = "BetterGitHubMobile" }
    install(HttpTimeout) {
        connectTimeoutMillis = 15_000
        socketTimeoutMillis = 30_000
        requestTimeoutMillis = 60_000
    }
    install(HttpRequestRetry) {
        // Only reads are repeated, so a flaky connection can't post a comment twice.
        retryIf(maxRetries = 2) { request, response -> request.method == HttpMethod.Get && response.status.value in 500..599 }
        // Has to be set as well, because Ktor repeats every request that ends in an exception otherwise.
        retryOnExceptionIf(maxRetries = 2) { request, cause -> request.method == HttpMethod.Get && !cause.isFinal }
        exponentialDelay()
    }
}

/** Whoever waited for a timeout shouldn't have to wait for two more. */
private val Throwable.isFinal: Boolean
    get() = this is CancellationException || this is HttpRequestTimeoutException ||
        this is ConnectTimeoutException || this is SocketTimeoutException
