package io.github.kuucheen.bettergithub.core.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.http.HttpMethod

internal expect fun platformHttpClient(configure: HttpClientConfig<*>.() -> Unit): HttpClient

fun createHttpClient(): HttpClient = platformHttpClient {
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
        exponentialDelay()
    }
}
