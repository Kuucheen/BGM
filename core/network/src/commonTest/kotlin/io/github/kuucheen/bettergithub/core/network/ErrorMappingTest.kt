package io.github.kuucheen.bettergithub.core.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject

class ErrorMappingTest {
    private suspend inline fun <reified E : GitHubException> failure(
        status: Int,
        body: String = "{}",
        vararg headers: Pair<String, String>,
        token: String? = "secret",
    ): E = assertFailsWith<E> { FakeServer(token = token) { reply(body, status, *headers) }.client.get<JsonObject>("/user") }

    private suspend inline fun <reified E : GitHubException> graphQlFailure(body: String): E =
        assertFailsWith<E> { FakeServer { reply(body) }.client.query(GreetingQuery) }

    @Test
    fun rejectedTokens() = runTest {
        assertTrue("no longer valid" in failure<GitHubException.Unauthorized>(401).message)
        assertFalse("no longer valid" in failure<GitHubException.Unauthorized>(401, token = null).message)
    }

    @Test
    fun missingScopesAreNamed() = runTest {
        val error = failure<GitHubException.Forbidden>(
            403,
            """{"message":"Must have admin rights to Repository."}""",
            "X-OAuth-Scopes" to "repo, gist",
            "X-Accepted-OAuth-Scopes" to "codespace",
        )
        assertEquals("Must have admin rights to Repository.", error.message)
        assertEquals(setOf("codespace"), error.missingScopes)
    }

    @Test
    fun scopesAreNotBlamedWithoutReason() = runTest {
        val enough = failure<GitHubException.Forbidden>(403, "{}", "X-OAuth-Scopes" to "repo", "X-Accepted-OAuth-Scopes" to "repo, admin:org")
        assertEquals(emptySet(), enough.missingScopes)
        // Fine-grained tokens have no scopes.
        assertEquals(emptySet(), failure<GitHubException.Forbidden>(403, "{}", "X-Accepted-OAuth-Scopes" to "repo").missingScopes)
    }

    @Test
    fun aUsedUpRateLimitEndsWhenGitHubSays() = runTest {
        val error = failure<GitHubException.RateLimited>(
            403,
            """{"message":"API rate limit exceeded"}""",
            "X-RateLimit-Limit" to "5000",
            "X-RateLimit-Remaining" to "0",
            "X-RateLimit-Reset" to "1900000000",
        )
        assertEquals(Instant.fromEpochSeconds(1_900_000_000), error.resetAt)
    }

    @Test
    fun secondaryRateLimitsAreShort() = runTest {
        // The hourly limit still has room here, so its reset has nothing to do with the problem.
        val plenty = arrayOf("X-RateLimit-Limit" to "5000", "X-RateLimit-Remaining" to "4000", "X-RateLimit-Reset" to "1900000000")
        val now = Clock.System.now()
        val named = failure<GitHubException.RateLimited>(403, """{"message":"You have exceeded a secondary rate limit."}""", *plenty)
        val unnamed = failure<GitHubException.RateLimited>(429, "", *plenty)
        val exact = failure<GitHubException.RateLimited>(403, "{}", *plenty, "Retry-After" to "7")
        assertTrue(assertNotNull(named.resetAt) in now + 55.seconds..now + 90.seconds)
        assertTrue(assertNotNull(unnamed.resetAt) in now + 55.seconds..now + 90.seconds)
        assertTrue(assertNotNull(exact.resetAt) in now + 6.seconds..now + 40.seconds)
    }

    @Test
    fun singleSignOnComesWithItsAddress() = runTest {
        val url = "https://github.com/orgs/octo-org/sso?authorization_request=A1"
        assertEquals(url, failure<GitHubException.SsoRequired>(403, "{}", "X-GitHub-SSO" to "required; url=$url").authorizeUrl)
        assertNull(failure<GitHubException.SsoRequired>(403, "{}", "X-GitHub-SSO" to "required").authorizeUrl)
    }

    @Test
    fun missingThings() = runTest {
        assertEquals("Not found, or you don't have access to it.", failure<GitHubException.NotFound>(404, """{"message":"Not Found"}""").message)
        assertEquals("Issues are disabled for this repo", failure<GitHubException.NotFound>(410, """{"message":"Issues are disabled for this repo"}""").message)
    }

    @Test
    fun rejectedInputIsExplained() = runTest {
        val error = failure<GitHubException.Validation>(
            422,
            """{"message":"Validation Failed","errors":[{"resource":"Issue","field":"title","code":"missing_field"},
                {"code":"custom","message":"body is too long"},"Something else"]}""",
        )
        assertEquals("Validation Failed\ntitle is missing field\nbody is too long\nSomething else", error.message)
        assertEquals("GitHub rejected the request (HTTP 400).", failure<GitHubException.Validation>(400, "<html>").message)
    }

    @Test
    fun conflictsAndServerErrors() = runTest {
        assertEquals("Merge conflict", failure<GitHubException.Conflict>(409, """{"message":"Merge conflict"}""").message)
        assertEquals(502, failure<GitHubException.Server>(502, "<html>").status)
    }

    @Test
    fun answersThatMakeNoSense() = runTest {
        failure<GitHubException.Unexpected>(200, "<html>")
        graphQlFailure<GitHubException.Unexpected>("<html>")
        graphQlFailure<GitHubException.Unexpected>("""{"data":null}""")
    }

    @Test
    fun graphQlErrorsAreToldApart() = runTest {
        fun error(type: String, message: String = "No") = """{"data":null,"errors":[{"type":"$type","message":"$message"}]}"""
        graphQlFailure<GitHubException.NotFound>(error("NOT_FOUND"))
        graphQlFailure<GitHubException.Forbidden>(error("FORBIDDEN"))
        graphQlFailure<GitHubException.RateLimited>(error("RATE_LIMITED"))
        graphQlFailure<GitHubException.SsoRequired>("""{"data":null,"errors":[{"message":"No","extensions":{"saml_failure":true}}]}""")
        assertEquals("Title can't be blank", graphQlFailure<GitHubException.Validation>(error("UNPROCESSABLE", "Title can't be blank")).message)
        val scopes = graphQlFailure<GitHubException.Forbidden>(
            error("INSUFFICIENT_SCOPES", "The 'x' field requires one of the following scopes: ['read:project'], but your token has only"),
        )
        assertEquals(setOf("read:project"), scopes.missingScopes)
    }

    @Test
    fun aFailureInsideOfGitHubIsNotBlamedOnTheUser() = runTest {
        val message = "Something went wrong while executing your query on 2026-01-01T10:00:00Z. Please include `A:1` when reporting this issue."
        val error = graphQlFailure<GitHubException.Server>("""{"data":null,"errors":[{"message":"$message"}]}""")
        assertNull(error.status)
        assertFalse("null" in error.message)
        // Without the field that was asked for there is nothing to show, and it must not look as if it didn't exist.
        graphQlFailure<GitHubException.Server>("""{"data":{"greeting":null},"errors":[{"message":"$message","path":["greeting"]}]}""")
    }

    @Test
    fun partialAnswersAreGoodEnoughForQueriesOnly() = runTest {
        val body = """{"data":{"greeting":"hello"},"errors":[{"type":"FORBIDDEN","message":"No","path":["other"]}]}"""
        assertEquals("hello", FakeServer { reply(body) }.client.query(GreetingQuery).greeting)
        assertFailsWith<GitHubException.Forbidden> { FakeServer { reply(body) }.client.mutate(GreetingMutation) }
    }
}
