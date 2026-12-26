package io.github.kuucheen.bettergithub.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import okio.IOException

class RequestsTest {
    @Serializable
    private data class Repo(val fullName: String, val stargazersCount: Int = 0)

    private val repo = """{"full_name":"octo-org/octo-repo","stargazers_count":3,"something_new":true}"""

    // region Cache

    @Test
    fun unchangedAnswersComeFromTheCache() = runTest {
        val server = FakeServer { request ->
            if (request.headers[HttpHeaders.IfNoneMatch] == "\"v1\"") reply("", 304) else reply(repo, 200, HttpHeaders.ETag to "\"v1\"")
        }
        assertEquals(Repo("octo-org/octo-repo", 3), server.client.get<Repo>("/repos/octo-org/octo-repo"))
        assertEquals(Repo("octo-org/octo-repo", 3), server.client.get<Repo>("/repos/octo-org/octo-repo"))
        assertEquals(listOf(null, "\"v1\""), server.requests.map { it.headers[HttpHeaders.IfNoneMatch] })
    }

    @Test
    fun documentsWithUploadedImagesAreLoadedAgain() = runTest {
        var signature = 1
        val server = FakeServer { request ->
            val image = """<img src="https://private-user-images.githubusercontent.com/1/2.png?jwt=${signature++}">"""
            if (request.headers[HttpHeaders.IfNoneMatch] != null) reply("", 304) else reply(image, 200, HttpHeaders.ETag to "\"v1\"")
        }
        val (first, second) = List(2) { server.client.getText("/readme", accept = GitHubClient.ACCEPT_HTML) }
        assertTrue("jwt=1" in first && "jwt=2" in second)
    }

    @Test
    fun anUnchangedPageStillKnowsTheNextOne() = runTest {
        val server = FakeServer { request ->
            if (request.headers[HttpHeaders.IfNoneMatch] != null) {
                reply("", 304)
            } else {
                reply("[$repo]", 200, HttpHeaders.ETag to "W/\"v1\"", HttpHeaders.Link to """<https://api.github.com/user/repos?page=2>; rel="next"""")
            }
        }
        repeat(2) { assertEquals("2", server.client.getPage<Repo>("/user/repos", null).nextCursor) }
    }

    @Test
    fun theCacheKeepsParametersFormatsAndAccountsApart() = runTest {
        val server = FakeServer { reply(repo, 200, HttpHeaders.ETag to "\"v1\"") }
        server.client.get<Repo>("/repo", "ref" to "main")
        server.client.get<Repo>("/repo", "ref" to "dev")
        server.client.getText("/repo", "ref" to "main")
        server.session = server.session.copy(cacheId = "second")
        server.client.get<Repo>("/repo", "ref" to "main")
        assertTrue(server.requests.none { HttpHeaders.IfNoneMatch in it.headers })
    }

    @Test
    fun theStoredAnswerComesFirst() = runTest {
        var stars = 1
        val server = FakeServer { reply("""{"full_name":"a/b","stargazers_count":${stars++}}""") }
        assertEquals(listOf(Cached(Repo("a/b", 1), true)), server.client.cachedGet<Repo>("/repo").toList())
        assertEquals(listOf(Cached(Repo("a/b", 1), false), Cached(Repo("a/b", 2), true)), server.client.cachedGet<Repo>("/repo").toList())
    }

    @Test
    fun theSameAnswerCanBeReadInDifferentWays() = runTest {
        val server = FakeServer { reply(repo) }
        assertEquals(Repo("octo-org/octo-repo", 3), server.client.cachedGet<Repo>("/repo").toList().last().value)
        val stored = server.client.cachedGet<JsonObject>("/repo").toList().first()
        assertEquals(false to 3, stored.isFresh to stored.value.size)
        assertEquals(Cached(Repo("octo-org/octo-repo", 3), false), server.client.cachedGet<Repo>("/repo").toList().first())
    }

    @Test
    fun recentAnswersOfAnotherAccountStayHidden() = runTest {
        val server = FakeServer { reply(repo) }
        server.client.cachedGet<Repo>("/repo").toList()
        server.session = server.session.copy(cacheId = "second")
        assertEquals(listOf(true), server.client.cachedGet<Repo>("/repo").toList().map { it.isFresh })
    }

    @Test
    fun theStoredAnswerIsThereWithoutAConnection() = runTest {
        val server = FakeServer { request -> if (request.method == HttpMethod.Get) reply(repo) else reply("""{"data":{"greeting":"hello"}}""") }
        server.client.get<Repo>("/repo")
        server.client.query(GreetingQuery)
        server.answer = { throw IOException("No route to host") }

        var error: Throwable? = null
        assertEquals(listOf(false), server.client.cachedGet<Repo>("/repo").catch { error = it }.toList().map { it.isFresh })
        assertTrue(error is GitHubException.Network)
        val greetings = server.client.cachedQuery(GreetingQuery).catch { error = it }.toList()
        assertEquals("hello" to false, greetings.single().let { it.value.greeting to it.isFresh })
        assertFailsWith<GitHubException.Network> { server.client.get<Repo>("/repo") }
    }

    @Test
    fun storedAnswersOfAnOlderAppAreIgnored() = runTest {
        val server = FakeServer { reply("""{"name":"old"}""") }
        server.client.get<JsonObject>("/repo")
        server.answer = { reply(repo) }
        assertEquals(listOf(true), server.client.cachedGet<Repo>("/repo").toList().map { it.isFresh })
    }

    @Test
    fun failuresDoNotReplaceStoredAnswers() = runTest {
        val server = FakeServer { reply("""{"data":{"greeting":"hello"}}""") }
        server.client.query(GreetingQuery)
        server.answer = { reply("""{"data":null,"errors":[{"message":"Something went wrong while executing your query."}]}""") }
        assertFailsWith<GitHubException.Server> { server.client.query(GreetingQuery) }
        val stored = server.client.cachedQuery(GreetingQuery).catch { }.toList()
        assertEquals("hello", stored.single().value.greeting)
    }

    // endregion

    // region Paging

    @Test
    fun pagesFollowTheLinkHeader() = runTest {
        val server = FakeServer { request ->
            val page = request.url.parameters["page"]?.toInt() ?: 1
            val link = """<https://api.github.com/x?page=1>; rel="first", <https://api.github.com/x?per_page=2&page=${page + 1}>; rel="next""""
            val headers = if (page < 2) arrayOf(HttpHeaders.Link to link) else emptyArray()
            reply("""{"total_count":3,"items":[{"full_name":"page/$page"}]}""", 200, *headers)
        }
        val first = server.client.getPage<Repo>("/x", null, "state" to "open", "label" to null, itemsKey = "items", perPage = 2)
        assertEquals(Page(listOf(Repo("page/1")), "2", 3), first)
        val second = server.client.getPage<Repo>("/x", first.nextCursor, "state" to "open", itemsKey = "items", perPage = 2)
        assertEquals(Page(listOf(Repo("page/2")), null, 3), second)
        assertEquals(listOf("state=open&per_page=2", "state=open&per_page=2&page=2"), server.requests.map { it.url.encodedQuery })
    }

    @Test
    fun cursorsArePassedOnUnchanged() = runTest {
        val server = FakeServer { reply("[]") }
        val cursor = nextPageFrom("""<https://api.github.com/orgs/o/audit-log?after=Y3Vyc29y%3D%3D&per_page=30>; rel="next"""")
        assertEquals("after:Y3Vyc29y%3D%3D", cursor)
        server.client.getPage<Repo>("/orgs/o/audit-log", cursor)
        assertEquals("Y3Vyc29y==", server.requests.single().url.parameters["after"])
    }

    @Test
    fun linkHeadersAreUnderstood() {
        assertNull(nextPageFrom(null))
        assertNull(nextPageFrom("""<https://api.github.com/x?page=1>; rel="prev", <https://api.github.com/x?page=1>; rel="first""""))
        // Commas inside of addresses are not the end of a link.
        val commas = """<https://api.github.com/x?page=1&state=a,b>; rel="prev", <https://api.github.com/x?page=3&state=a,b>; rel="next", """ +
            """<https://api.github.com/x?page=9&state=a,b>; rel="last""""
        assertEquals("3", nextPageFrom(commas))
    }

    // endregion

    // region Token

    @Test
    fun onlyGitHubGetsTheToken() = runTest {
        val server = FakeServer { reply(repo) }
        val trusted = listOf("/user", "https://api.github.com/user", "https://uploads.github.com/repos/o/r/releases/1/assets")
        val others = listOf(
            "https://example.com/user",
            "https://api.github.com.example.com/user",
            "https://api.github.com@example.com/user",
            "https://raw.githubusercontent.com/o/r/main/README.md",
            "http://api.github.com/user",
            "https://api.github.com:8443/user",
        )
        trusted.forEach { server.client.getBytes(it) }
        assertEquals(trusted.map { "Bearer secret" }, server.requests.map { it.token })
        server.requests.clear()
        others.forEach { server.client.getBytes(it) }
        assertEquals(others.map { null }, server.requests.map { it.token })
    }

    @Test
    fun aRedirectDoesNotTakeTheTokenAlong() = runTest {
        val server = FakeServer { request ->
            if (request.url.host == "api.github.com") reply("", 302, HttpHeaders.Location to "https://storage.example.com/log.txt") else reply("log")
        }
        assertEquals("log", server.client.getBytes("/repos/o/r/actions/jobs/1/logs").decodeToString())
        assertEquals(listOf("api.github.com" to "Bearer secret", "storage.example.com" to null), server.requests.map { it.url.host to it.token })
    }

    @Test
    fun enterpriseServersOnlyGetTheirOwnToken() = runTest {
        val server = FakeServer(GitHubHost.enterprise("github.example.com"), "enterprise") { reply(repo) }
        server.client.getBytes("/user")
        server.client.getBytes("https://api.github.com/user")
        assertEquals("https://github.example.com/api/v3/user", server.requests.first().url.toString())
        assertEquals(listOf("Bearer enterprise", null), server.requests.map { it.token })
    }

    @Test
    fun withoutAnAccountThereIsNoToken() = runTest {
        val server = FakeServer(token = null) { reply(repo) }
        server.client.get<Repo>("/repo")
        assertNull(server.requests.single().token)
    }

    // endregion

    @Test
    fun bodiesLeaveOutWhatIsNotSet() = runTest {
        val server = FakeServer { reply("", 204) }
        server.client.patch<Unit>("/x", jsonBody("title" to "a", "body" to null, "milestone" to JsonNull, "labels" to listOf("bug"), "count" to 2))
        assertEquals("""{"title":"a","milestone":null,"labels":["bug"],"count":2}""", server.requests.single().text)
        assertEquals(HttpMethod.Patch, server.requests.single().method)
    }

    @Test
    fun yesAndNoAnswers() = runTest {
        assertTrue(FakeServer { reply("", 204) }.client.check("/user/starred/a/b"))
        assertEquals(false, FakeServer { reply("", 404) }.client.check("/user/starred/a/b"))
        assertFailsWith<GitHubException.Unauthorized> { FakeServer { reply("", 401) }.client.check("/user/starred/a/b") }
    }

    @Test
    fun addressesInsideOfParametersAreNotMistakenForTheAddress() = runTest {
        val server = FakeServer { reply(repo) }
        server.client.get<Repo>("/search?q=https://example.com")
        assertEquals("api.github.com", server.requests.single().url.host)
    }

    @Test
    fun cancellingIsNotAnError() = runTest {
        val server = FakeServer { throw CancellationException("Left the screen") }
        assertFailsWith<CancellationException> { server.client.get<Repo>("/repo") }
    }

    @Test
    fun limitsAndScopesAreRemembered() = runTest {
        val limit = arrayOf("X-RateLimit-Limit" to "5000", "X-RateLimit-Remaining" to "4999", "X-RateLimit-Reset" to "1900000000")
        val server = FakeServer { reply(repo, 200, *limit, "X-OAuth-Scopes" to "repo, gist") }
        server.client.get<Repo>("/repo")
        assertEquals(4999, server.client.rateLimit.value?.remaining)
        assertEquals(setOf("repo", "gist"), server.client.scopes.value)
    }

    @Test
    fun scopesOfThePreviousAccountAreForgotten() = runTest {
        val server = FakeServer { reply("{}", 200, "X-OAuth-Scopes" to "repo") }
        server.client.get<JsonElement>("/user")
        assertEquals(setOf("repo"), server.client.scopes.value)
        server.session = Session(GitHubHost.GitHubCom, "github_pat_x", "second")
        server.answer = { reply("{}") }
        server.client.get<JsonElement>("/user")
        assertNull(server.client.scopes.value)
    }

    @Test
    fun changesReachRepositoriesThatWereRenamed() = runTest {
        val server = FakeServer { request ->
            if (request.url.encodedPath == "/repos/old/name/issues") {
                reply("{}", 307, "Location" to "https://api.github.com/repositories/1/issues")
            } else {
                reply("{}", 201)
            }
        }
        server.client.post<JsonElement>("/repos/old/name/issues", jsonBody("title" to "Hello"))
        assertEquals(listOf("""{"title":"Hello"}""", """{"title":"Hello"}"""), server.requests.map { it.text })
        assertEquals("Bearer secret", server.requests.last().token)

        server.requests.clear()
        server.answer = { reply("{}", 307, "Location" to "https://example.com/") }
        assertFailsWith<GitHubException> { server.client.post<JsonElement>("/repos/old/name/issues", jsonBody("title" to "Hello")) }
        assertEquals(1, server.requests.size)
    }

    @Test
    fun onlyReadsAreRepeated() = runTest {
        var requests = 0
        val http = HttpClient(
            MockEngine {
                requests++
                throw IOException("Connection reset")
            },
        ) { configureForGitHub() }
        assertFailsWith<IOException> { http.post("https://api.github.com/graphql") }
        assertEquals(1, requests)
        assertFailsWith<IOException> { http.get("https://api.github.com/user") }
        assertEquals(4, requests)
    }

    @Serializable
    private class Dated(val date: Instant)

    @Test
    fun unreadableDatesAreReportedLikeOtherNonsense() = runTest {
        val server = FakeServer { reply("""{"date": "yesterday"}""") }
        assertFailsWith<GitHubException.Unexpected> { server.client.get<Dated>("/user") }
    }
}
