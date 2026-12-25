package io.github.kuucheen.bettergithub.feature.search

import io.github.kuucheen.bettergithub.core.network.createHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.accept
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf

private val operationName = Regex(""""operationName":"(\w+)"""")

/**
 * Real data from the proxy, but nothing about the account behind it: GraphQL operations that ask for that are answered
 * with [fixtures], by their name, and nothing is starred.
 */
internal fun proxyWithFixtures(fixtures: Map<String, String>): HttpClient {
    val proxy = createHttpClient()
    return HttpClient(
        MockEngine { request ->
            val body = request.body.toByteArray().decodeToString()
            fixtures[operationName.find(body)?.groupValues?.get(1)]?.let { return@MockEngine respond(it) }
            val response = proxy.request(request.url) {
                method = request.method
                request.headers[HttpHeaders.Accept]?.let { accept(ContentType.parse(it)) }
                if (body.isNotEmpty()) setBody(TextContent(body, ContentType.Application.Json))
            }
            respond(
                response.bodyAsText().replace(""""viewerHasStarred":true""", """"viewerHasStarred":false"""),
                response.status,
                response.headers[HttpHeaders.Link]?.let { headersOf(HttpHeaders.Link, it) } ?: headersOf(),
            )
        },
    )
}
