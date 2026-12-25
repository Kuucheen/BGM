package io.github.kuucheen.bettergithub.feature.discussions

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.github.kuucheen.bettergithub.core.network.Session
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.content.TextContent
import io.ktor.http.encodedPath
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import okio.FileSystem
import okio.SYSTEM

/** A [GitHubClient] that answers every request with [response] and remembers what it was asked. */
class FakeGitHub(private val response: String) {
    val requests = mutableListOf<String>()

    private val engine = MockEngine { request ->
        val body = (request.body as? TextContent)?.text
        requests += listOfNotNull(request.method.value, request.url.encodedPath, body).joinToString(" ")
        respond(response, headers = headersOf(HttpHeaders.ContentType, "application/json"))
    }

    val client = GitHubClient(
        HttpClient(engine),
        ResponseCache(FileSystem.SYSTEM, FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "bettergithub-tests", Dispatchers.Unconfined),
    ) { Session(GitHubHost.GitHubCom, "token", "test") }
}
