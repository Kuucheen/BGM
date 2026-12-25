package io.github.kuucheen.bettergithub.feature.projects

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.github.kuucheen.bettergithub.core.network.Session
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import okio.FileSystem

/** Answers GraphQL operations by name and remembers what it was asked. */
class FakeGitHub(
    private val responses: Map<String, String> = emptyMap(),
    private val scopes: String = "project, repo",
    private val refuses: (body: String) -> Boolean = { false },
) {
    val requests = mutableListOf<String>()

    private val engine = MockEngine { request ->
        val body = (request.body as? TextContent)?.text.orEmpty()
        requests += body
        val name = Regex("\"operationName\":\"(\\w+)\"").find(body)?.groupValues?.get(1)
        val headers = headersOf(
            HttpHeaders.ContentType to listOf("application/json"),
            "X-OAuth-Scopes" to listOf(scopes),
        )
        respond(if (refuses(body)) REFUSAL else responses[name] ?: "{\"data\":{}}", headers = headers)
    }

    val client = GitHubClient(
        HttpClient(engine),
        ResponseCache(
            FileSystem.SYSTEM,
            FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "bettergithub-projects-tests-${Random.nextInt()}",
            Dispatchers.Unconfined,
        ),
    ) { Session(GitHubHost.GitHubCom, "token", "test") }

    private companion object {
        const val REFUSAL = """{"data":null,"errors":[{"type":"UNPROCESSABLE","message":"Not possible"}]}"""
    }
}
