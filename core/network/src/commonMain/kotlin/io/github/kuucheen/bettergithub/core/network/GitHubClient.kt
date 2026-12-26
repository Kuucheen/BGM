package io.github.kuucheen.bettergithub.core.network

import com.apollographql.apollo.api.Error
import com.apollographql.apollo.api.Mutation
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.api.Query
import com.apollographql.apollo.api.composeJsonRequest
import com.apollographql.apollo.api.json.buildJsonString
import com.apollographql.apollo.api.json.jsonReader
import com.apollographql.apollo.api.parseResponse
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.Url
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.content.TextContent
import io.ktor.http.decodeURLQueryComponent
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.serializer
import okio.Buffer

/** Remaining requests as last reported by GitHub. */
data class RateLimit(val limit: Int, val remaining: Int, val resetAt: Instant)

/**
 * The one way the app talks to GitHub, for GraphQL operations and REST endpoints alike.
 *
 * All functions throw [GitHubException] on failure. The `cached…` variants return a flow that first emits the
 * response stored on the device (if there is one) and then the fresh one.
 */
class GitHubClient(
    private val http: HttpClient,
    private val cache: ResponseCache,
    private val sessions: SessionProvider,
) {
    private val _rateLimit = MutableStateFlow<RateLimit?>(null)
    val rateLimit: StateFlow<RateLimit?> = _rateLimit.asStateFlow()

    private val _scopes = MutableStateFlow<Set<String>?>(null)

    private var scopesSession: Session? = null

    /** OAuth scopes of the current token. Null until known, and for fine-grained tokens, which have none. */
    val scopes: StateFlow<Set<String>?> = _scopes.asStateFlow()

    val host: GitHubHost get() = sessions.current().host

    // region GraphQL

    suspend fun <D : Query.Data> query(query: Query<D>): D {
        val session = sessions.current()
        val body = query.requestBody()
        val text = postGraphQl(session, body)
        return query.parse(text).also {
            cache.write(session.cacheId, body, ResponseCache.Entry(null, text))
            cache.remember(session.cacheId, body, query::class, it)
        }
    }

    /** Emits the last known result, then the current one. */
    fun <D : Query.Data> cachedQuery(query: Query<D>): Flow<Cached<D>> = flow {
        val cacheId = sessions.current().cacheId
        val body = query.requestBody()
        stored(cacheId, body, query::class) { query.parse(it) }?.let { emit(Cached(it, isFresh = false)) }
        emit(Cached(query(query), isFresh = true))
    }

    /** The last answer to a request from memory or else from disk, where it still has to be read with [parse]. */
    private suspend fun <T> stored(cacheId: String, key: String, type: Any, parse: (String) -> T): T? {
        @Suppress("UNCHECKED_CAST")
        cache.recall(cacheId, key, type)?.let { return it as T }
        val entry = cache.read(cacheId, key) ?: return null
        // An app update can change what is read from an answer, in which case the old one no longer parses.
        return try {
            parse(entry.body)
        } catch (_: GitHubException) {
            null
        }
    }

    suspend fun <D : Mutation.Data> mutate(mutation: Mutation<D>): D =
        mutation.parse(postGraphQl(sessions.current(), mutation.requestBody()), allowPartial = false)

    private fun Operation<*>.requestBody(): String = buildJsonString { composeJsonRequest(this) }

    private suspend fun postGraphQl(session: Session, body: String): String =
        send(session, HttpMethod.Post, session.host.graphqlUrl) {
            setBody(TextContent(body, ContentType.Application.Json))
        }.text()

    private fun <D : Operation.Data> Operation<D>.parse(text: String, allowPartial: Boolean = true): D {
        val response = try {
            parseResponse(Buffer().writeUtf8(text).jsonReader())
        } catch (e: Exception) {
            throw GitHubException.Unexpected("GitHub sent a response the app doesn't understand.", e)
        }
        val errors = response.errors.orEmpty()
        val data = response.data
        // Without this, a repository that GitHub failed to load would look like one that doesn't exist.
        if (errors.any { it.isServerFailure && it.path?.size == 1 }) throw GitHubException.Server()
        // Queries often succeed in part, for example when one organization in a list enforces SSO.
        if (data != null && (allowPartial || errors.isEmpty())) return data
        throw errors.toException() ?: response.exception?.let {
            GitHubException.Unexpected("GitHub sent a response the app doesn't understand.", it)
        } ?: GitHubException.Unexpected("GitHub returned an empty response.")
    }

    private fun List<Error>.toException(): GitHubException? {
        if (isEmpty()) return null
        val message = joinToString("\n") { it.message }
        val types = mapNotNull { (it.nonStandardFields?.get("type") ?: it.extensions?.get("type"))?.toString() }
        return when {
            any { it.extensions?.get("saml_failure") == true } -> GitHubException.SsoRequired(null)
            "RATE_LIMITED" in types || "RATE_LIMIT" in types -> GitHubException.RateLimited(_rateLimit.value?.resetAt)
            "INSUFFICIENT_SCOPES" in types -> GitHubException.Forbidden(
                message = "Your token is missing a permission for this.",
                missingScopes = SCOPES_PATTERN.find(message)?.groupValues?.get(1)
                    ?.split(',')?.map { it.trim().trim('\'', '"') }?.toSet().orEmpty(),
            )
            "NOT_FOUND" in types -> GitHubException.NotFound(message)
            "FORBIDDEN" in types -> GitHubException.Forbidden(message)
            any { it.isServerFailure } -> GitHubException.Server()
            else -> GitHubException.Validation(message)
        }
    }

    /** GitHub gives these no type, only a message that ends in an id for its support. */
    private val Error.isServerFailure: Boolean get() = message.startsWith("Something went wrong while executing your query")

    // endregion

    // region REST

    suspend inline fun <reified T> get(path: String, vararg parameters: Pair<String, Any?>): T =
        get(serializer<T>(), path, parameters.toList())

    suspend fun <T> get(serializer: KSerializer<T>, path: String, parameters: List<Pair<String, Any?>>): T =
        decode(serializer, getWithEtag(path, parameters).body)

    /** Emits the last known result, then the current one. */
    inline fun <reified T> cachedGet(path: String, vararg parameters: Pair<String, Any?>): Flow<Cached<T>> =
        cachedGet(serializer<T>(), path, parameters.toList())

    fun <T> cachedGet(serializer: KSerializer<T>, path: String, parameters: List<Pair<String, Any?>>): Flow<Cached<T>> =
        flow {
            val key = cacheKey(path, parameters)
            val old = stored(sessions.current().cacheId, key, serializer.descriptor) { decode(serializer, it) }
            if (old != null) emit(Cached(old, isFresh = false))
            // Somebody may have switched accounts since, and the answer belongs to the one it is requested with.
            val cacheId = sessions.current().cacheId
            val fresh = get(serializer, path, parameters)
            if (fresh != null) cache.remember(cacheId, key, serializer.descriptor, fresh)
            emit(Cached(fresh, isFresh = true))
        }

    /**
     * Loads one page of a list endpoint. [cursor] is null for the first page, then [Page.nextCursor].
     * [itemsKey] names the array inside endpoints that wrap their items, such as `workflow_runs`.
     */
    suspend inline fun <reified T> getPage(
        path: String,
        cursor: String?,
        vararg parameters: Pair<String, Any?>,
        itemsKey: String? = null,
        perPage: Int = 30,
    ): Page<T> = getPage(serializer<T>(), path, cursor, parameters.toList(), itemsKey, perPage)

    suspend fun <T> getPage(
        serializer: KSerializer<T>,
        path: String,
        cursor: String?,
        parameters: List<Pair<String, Any?>>,
        itemsKey: String?,
        perPage: Int,
    ): Page<T> {
        val pageParameter = when {
            cursor == null -> null
            ':' in cursor -> cursor.substringBefore(':') to cursor.substringAfter(':').decodeURLQueryComponent()
            else -> "page" to cursor
        }
        val response = getWithEtag(path, parameters + listOfNotNull("per_page" to perPage, pageParameter))
        val root = decode(JsonElement.serializer(), response.body)
        val array = if (itemsKey == null) root else (root as? JsonObject)?.get(itemsKey)
        val items = (array as? JsonArray).orEmpty().map { decodeElement(serializer, it) }
        val total = ((root as? JsonObject)?.get("total_count") as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
        return Page(items, nextPageFrom(response.link), total)
    }

    suspend inline fun <reified T> post(path: String, body: JsonElement? = null): T =
        requestJson(serializer<T>(), HttpMethod.Post, path, body)

    suspend inline fun <reified T> put(path: String, body: JsonElement? = null): T =
        requestJson(serializer<T>(), HttpMethod.Put, path, body)

    suspend inline fun <reified T> patch(path: String, body: JsonElement? = null): T =
        requestJson(serializer<T>(), HttpMethod.Patch, path, body)

    suspend fun delete(path: String, body: JsonElement? = null) {
        requestJson(serializer<Unit>(), HttpMethod.Delete, path, body)
    }

    /** Sends a request with a JSON body. Use [Unit] as the type when the response has no content. */
    suspend fun <T> requestJson(serializer: KSerializer<T>, method: HttpMethod, path: String, body: JsonElement?): T {
        val text = send(sessions.current(), method, url(path)) {
            if (body != null) setBody(TextContent(body.toString(), ContentType.Application.Json))
        }.text()
        @Suppress("UNCHECKED_CAST")
        if (serializer.descriptor.serialName == "kotlin.Unit") return Unit as T
        return decode(serializer, text)
    }

    /** For endpoints that answer yes with 204 and no with 404, such as `/user/starred/{owner}/{repo}`. */
    suspend fun check(path: String): Boolean = try {
        send(sessions.current(), HttpMethod.Get, url(path))
        true
    } catch (_: GitHubException.NotFound) {
        false
    }

    /** Loads text in another representation, such as `application/vnd.github.html` or `application/vnd.github.diff`. */
    suspend fun getText(path: String, vararg parameters: Pair<String, Any?>, accept: String = ACCEPT_RAW): String =
        getWithEtag(path, parameters.toList(), accept).body

    suspend fun getBytes(path: String, vararg parameters: Pair<String, Any?>, accept: String = ACCEPT_RAW): ByteArray =
        guarded {
            send(sessions.current(), HttpMethod.Get, url(path), accept) {
                parameters(parameters.toList())
                allowLongTransfer()
            }.bodyAsBytes()
        }

    /** Uploads a file, for example a release asset. [url] may be absolute. */
    suspend inline fun <reified T> upload(url: String, bytes: ByteArray, contentType: String): T =
        upload(serializer<T>(), url, bytes, contentType)

    suspend fun <T> upload(serializer: KSerializer<T>, url: String, bytes: ByteArray, contentType: String): T {
        val type = runCatching { ContentType.parse(contentType) }.getOrDefault(ContentType.Application.OctetStream)
        val text = send(sessions.current(), HttpMethod.Post, url(url)) {
            setBody(ByteArrayContent(bytes, type))
            allowLongTransfer()
        }.text()
        return decode(serializer, text)
    }

    /** Large files take as long as they take. A connection that stalls is still given up. */
    private fun HttpRequestBuilder.allowLongTransfer() = timeout { requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS }

    /** Renders Markdown the way GitHub does. [context] is `owner/name`, which makes `#123` and `@user` links work. */
    suspend fun renderMarkdown(text: String, context: String? = null): String {
        val body = JsonObject(
            buildMap {
                put("text", JsonPrimitive(text))
                put("mode", JsonPrimitive(if (context == null) "markdown" else "gfm"))
                if (context != null) put("context", JsonPrimitive(context))
            },
        )
        return send(sessions.current(), HttpMethod.Post, url("/markdown")) {
            setBody(TextContent(body.toString(), ContentType.Application.Json))
        }.text()
    }

    private class RestResponse(val body: String, val link: String?)

    private suspend fun getWithEtag(
        path: String,
        parameters: List<Pair<String, Any?>>,
        accept: String = ACCEPT_JSON,
    ): RestResponse {
        val session = sessions.current()
        val key = cacheKey(path, parameters) + if (accept == ACCEPT_JSON) "" else "#$accept"
        // Answers of 304 Not Modified don't count against the rate limit.
        val stored = cache.read(session.cacheId, key)
        val response = send(session, HttpMethod.Get, url(path), accept) {
            parameters(parameters)
            stored?.takeUnless { SIGNED_FILE in it.body }?.etag?.let { header(HttpHeaders.IfNoneMatch, it.substringBefore(ETAG_SEPARATOR)) }
        }
        if (response.status.value == 304 && stored != null) {
            return RestResponse(stored.body, stored.etag?.substringAfter(ETAG_SEPARATOR, "")?.ifEmpty { null })
        }
        val body = response.text()
        val link = response.headers[HttpHeaders.Link]
        val etag = response.headers[HttpHeaders.ETag]?.let { it + ETAG_SEPARATOR + link.orEmpty() }
        cache.write(session.cacheId, key, ResponseCache.Entry(etag, body))
        return RestResponse(body, link)
    }

    // endregion

    private suspend fun send(
        session: Session,
        method: HttpMethod,
        url: String,
        accept: String = ACCEPT_JSON,
        configure: HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse {
        val response = request(session, method, url, accept, configure)
        // Ktor only follows redirects of reads. GitHub answers with these after a repository was renamed.
        val moved = response.headers[HttpHeaders.Location]
            ?.takeIf { response.status.value in REPEATING_REDIRECTS && guarded { it.isTrustedBy(session) } }
        val answer = if (moved == null) response else request(session, method, moved, accept, configure)
        if (answer.status.value !in 200..299 && answer.status.value != 304) throw answer.toException(session)
        return answer
    }

    private suspend fun request(
        session: Session,
        method: HttpMethod,
        url: String,
        accept: String,
        configure: HttpRequestBuilder.() -> Unit,
    ): HttpResponse {
        val response = guarded {
            http.request(url) {
                this.method = method
                header(HttpHeaders.Accept, accept)
                header("X-GitHub-Api-Version", API_VERSION)
                // Links from API responses can point elsewhere, and the token must never leave GitHub.
                if (session.token != null && url.isTrustedBy(session)) {
                    header(HttpHeaders.Authorization, "Bearer ${session.token}")
                }
                configure()
            }
        }
        response.recordMetadata(session)
        return response
    }

    private fun String.isTrustedBy(session: Session): Boolean = Url(this).origin in session.trustedOrigins()

    private fun Session.trustedOrigins(): Set<String> =
        setOf(Url(host.apiUrl).origin, Url(host.graphqlUrl).origin, Url(host.uploadUrl).origin)

    /** Includes the protocol, so that the token isn't sent unencrypted either. */
    private val Url.origin: String get() = "${protocol.name}://$host:$port"

    private fun HttpResponse.recordMetadata(session: Session) {
        val limit = headers["X-RateLimit-Limit"]?.toIntOrNull()
        val remaining = headers["X-RateLimit-Remaining"]?.toIntOrNull()
        val reset = headers["X-RateLimit-Reset"]?.toLongOrNull()
        if (limit != null && remaining != null && reset != null) {
            _rateLimit.value = RateLimit(limit, remaining, Instant.fromEpochSeconds(reset))
        }
        // An answer for the account from before a switch says nothing about the current one.
        if (session != sessions.current()) return
        if (session != scopesSession) {
            scopesSession = session
            _scopes.value = null
        }
        headers["X-OAuth-Scopes"]?.let { _scopes.value = it.scopeSet() }
    }

    private suspend fun HttpResponse.toException(session: Session): GitHubException {
        val text = text()
        val body = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
        val message = body.describe()
        val retryAfter = headers[HttpHeaders.RetryAfter]?.toLongOrNull()
        return when (status.value) {
            401 -> if (session.token == null) {
                GitHubException.Unauthorized()
            } else {
                GitHubException.Unauthorized("Your sign-in is no longer valid. Please sign in again.")
            }
            403, 429 -> {
                val sso = headers["X-GitHub-SSO"]
                val usedUp = headers["X-RateLimit-Remaining"] == "0"
                // The limit for too many requests at once is often only named in the message.
                val limited = usedUp || retryAfter != null || status.value == 429 || message?.contains("secondary rate limit") == true
                when {
                    sso != null -> GitHubException.SsoRequired(sso.substringAfter("url=", "").ifEmpty { null })
                    limited -> GitHubException.RateLimited(
                        if (retryAfter == null && usedUp) {
                            _rateLimit.value?.resetAt
                        } else {
                            Clock.System.now() + (retryAfter ?: SECONDARY_LIMIT_SECONDS).seconds
                        },
                    )
                    else -> {
                        val accepted = headers["X-Accepted-OAuth-Scopes"]?.scopeSet().orEmpty()
                        val granted = headers["X-OAuth-Scopes"]?.scopeSet()
                        val missing = if (granted == null || granted.any { it in accepted }) emptySet() else accepted
                        GitHubException.Forbidden(message ?: "You are not allowed to do that.", missing)
                    }
                }
            }
            404, 410 -> GitHubException.NotFound(
                message?.takeUnless { it == "Not Found" } ?: "Not found, or you don't have access to it.",
            )
            409 -> GitHubException.Conflict(message ?: "Something changed in the meantime. Refresh and try again.")
            in 400..499 -> GitHubException.Validation(message ?: "GitHub rejected the request (HTTP ${status.value}).")
            else -> GitHubException.Server(status.value)
        }
    }

    /** Combines `message` and the entries of `errors`, which can be strings or objects. */
    private fun JsonObject?.describe(): String? {
        if (this == null) return null
        val details = (this["errors"] as? JsonArray).orEmpty().mapNotNull { error ->
            when (error) {
                is JsonPrimitive -> error.contentOrNull
                is JsonObject -> (error["message"] as? JsonPrimitive)?.contentOrNull ?: run {
                    val field = (error["field"] as? JsonPrimitive)?.contentOrNull
                    val code = (error["code"] as? JsonPrimitive)?.contentOrNull?.replace('_', ' ')
                    listOfNotNull(field, code).joinToString(" is ").ifEmpty { null }
                }
                else -> null
            }
        }
        val message = (this["message"] as? JsonPrimitive)?.contentOrNull
        return (listOfNotNull(message) + details).distinct().joinToString("\n").ifEmpty { null }
    }

    private suspend fun HttpResponse.text(): String = guarded { bodyAsText() }

    private suspend inline fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: GitHubException) {
        throw e
    } catch (e: Exception) {
        throw GitHubException.Network(e)
    }

    private fun HttpRequestBuilder.parameters(parameters: List<Pair<String, Any?>>) {
        parameters.forEach { (name, value) -> if (value != null) parameter(name, value) }
    }

    private fun url(path: String): String =
        if (path.startsWith("https://") || path.startsWith("http://")) path else sessions.current().host.apiUrl + "/" + path.trimStart('/')

    private fun cacheKey(path: String, parameters: List<Pair<String, Any?>>): String =
        path.trimStart('/') + parameters.filter { it.second != null }.joinToString("&", "?") { "${it.first}=${it.second}" }

    /** Besides `SerializationException`, which is one of them, values such as dates throw an [IllegalArgumentException]. */
    private fun <T> decode(serializer: KSerializer<T>, text: String): T = try {
        json.decodeFromString(serializer, text)
    } catch (e: IllegalArgumentException) {
        throw GitHubException.Unexpected("GitHub sent a response the app doesn't understand.", e)
    }

    private fun <T> decodeElement(serializer: KSerializer<T>, element: JsonElement): T = try {
        json.decodeFromJsonElement(serializer, element)
    } catch (e: IllegalArgumentException) {
        throw GitHubException.Unexpected("GitHub sent a response the app doesn't understand.", e)
    }

    companion object {
        const val ACCEPT_JSON = "application/vnd.github+json"
        const val ACCEPT_RAW = "application/vnd.github.raw+json"
        const val ACCEPT_HTML = "application/vnd.github.html+json"
        const val ACCEPT_DIFF = "application/vnd.github.diff"
        const val ACCEPT_STAR = "application/vnd.github.star+json"
        private const val API_VERSION = "2022-11-28"
        private const val ETAG_SEPARATOR = '\u001F'

        /**
         * Images and videos that were uploaded to GitHub have addresses that work for five minutes. GitHub says "not modified" when
         * only they are new, so documents that contain them always have to be loaded again.
         */
        private const val SIGNED_FILE = "https://private-user-images.githubusercontent.com/"
        private val REPEATING_REDIRECTS = setOf(307, 308)

        /** How long GitHub asks to wait at least when it doesn't say anything else. */
        private const val SECONDARY_LIMIT_SECONDS = 60L
        private val SCOPES_PATTERN = Regex("""requires one of the following scopes: \[([^\]]*)]""")

        /** Reads GitHub's snake_case fields into camelCase properties and ignores what the app doesn't use. */
        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            coerceInputValues = true
            namingStrategy = kotlinx.serialization.json.JsonNamingStrategy.SnakeCase
        }
    }
}

private fun String.scopeSet(): Set<String> = split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

/** Builds a request body. Null values are left out; use [JsonNull] to send an explicit null. */
fun jsonBody(vararg fields: Pair<String, Any?>): JsonObject = JsonObject(
    fields.mapNotNull { (name, value) -> value?.let { name to it.toJson() } }.toMap(),
)

private fun Any?.toJson(): JsonElement = when (this) {
    null -> JsonNull
    is JsonElement -> this
    is String -> JsonPrimitive(this)
    is Boolean -> JsonPrimitive(this)
    is Number -> JsonPrimitive(this)
    is Iterable<*> -> JsonArray(map { it.toJson() })
    is Map<*, *> -> JsonObject(entries.associate { it.key.toString() to it.value.toJson() })
    else -> JsonPrimitive(toString())
}
