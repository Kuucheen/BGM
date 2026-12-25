package io.github.kuucheen.bettergithub.feature.home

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
import io.ktor.http.encodedPath
import io.ktor.http.headersOf

private val operationName = Regex(""""operationName":"(\w+)"""")

/**
 * Real data from the proxy, but nothing about the account behind it: what asks for that is answered with [fixtures], by the
 * name of the GraphQL operation or the path, and nothing is starred.
 */
internal fun proxyWithFixtures(fixtures: Map<String, String>): HttpClient {
    val proxy = createHttpClient()
    return HttpClient(
        MockEngine { request ->
            val body = request.body.toByteArray().decodeToString()
            val name = operationName.find(body)?.groupValues?.get(1) ?: request.url.encodedPath
            fixtures[name]?.let { return@MockEngine respond(it) }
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
