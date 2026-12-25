package io.github.kuucheen.bettergithub.feature.reposettings

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.github.kuucheen.bettergithub.core.network.Session
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.FileSystem

/** Something that was sent to change the repository. For GraphQL, [path] is the name of the mutation and [body] its input. */
data class Change(val method: String, val path: String, val body: JsonElement?)

/** Answers GET requests by path and GraphQL operations by name from [answers], and remembers all changes. */
class FakeGitHub(dispatcher: CoroutineDispatcher, private val answers: Map<String, String> = emptyMap()) {
    val changes = mutableListOf<Change>()

    /** The status of all answers to changes. */
    var changeStatus = HttpStatusCode.OK

    private val engine = MockEngine(
        MockEngineConfig().apply {
            this.dispatcher = dispatcher
            addHandler { request ->
                val body = (request.body as? TextContent)?.text?.let { Json.parseToJsonElement(it).jsonObject }
                val operation = body?.get("operationName")?.jsonPrimitive?.content
                val path = operation ?: request.url.encodedPath
                val answer = answers[path]
                when {
                    request.method != HttpMethod.Get && operation == null -> {
                        changes += Change(request.method.value, path, body)
                        respond(answer ?: """{"message":"No"}""", changeStatus)
                    }
                    operation != null && "mutation" in body["query"].toString().take(20) -> {
                        changes += Change("mutation", path, body["variables"]?.jsonObject?.get("input")?.jsonObject)
                        respond(answer ?: """{"data":{}}""")
                    }
                    answer == null -> respond("""{"message":"Not Found"}""", HttpStatusCode.NotFound)
                    else -> respond(answer)
                }
            }
        },
    )

    val client = GitHubClient(
        HttpClient(engine),
        ResponseCache(FileSystem.SYSTEM, FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "reposettings-test-${Random.nextLong()}", dispatcher),
    ) { Session(GitHubHost.GitHubCom, "token", "test") }
}
