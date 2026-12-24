package io.github.kuucheen.bettergithub.feature.releases

import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.SessionProvider
import io.github.kuucheen.bettergithub.core.testing.screenTest
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodedPath
import kotlinx.coroutines.runBlocking
import org.koin.dsl.bind
import org.koin.dsl.module
import kotlin.test.Test

/** Packages need a token with a scope most don't have, so these tests show made-up answers in GitHub's format. */
class PackageScreensTest {
    private val fixtures = module {
        single {
            HttpClient(
                MockEngine { request ->
                    val body = answer(request.url.encodedPath, request.url.parameters["package_type"])
                    respond(body ?: """{"message":"Not Found"}""", if (body == null) HttpStatusCode.NotFound else HttpStatusCode.OK)
                },
            )
        }
        single {
            AccountManager(
                get(), get(), get(), get(),
            ).also { runBlocking { it.signIn(GitHubHost.GitHubCom, "token") } }
        } bind SessionProvider::class
    }

    @Test
    fun packages() = screenTest(Route.Packages("octocat"), releasesFeature, extraModule = fixtures) {
        waitForContent(settleMillis = 600)
        screenshot("packages-list")
    }

    @Test
    fun container() = screenTest(
        Route.Package("octocat", "container", "tools/web"),
        releasesFeature,
        theme = PrimerThemeName.Light,
        extraModule = fixtures,
    ) {
        waitForContent(settleMillis = 600)
        screenshot("package")
    }

    private fun answer(path: String, type: String?): String? = when (path) {
        "/user" -> """{"id":1,"login":"octocat","avatar_url":""}"""
        "/users/octocat" -> """{"login":"octocat","type":"User"}"""
        "/users/octocat/packages" -> when (type) {
            "container" -> "[$CONTAINER]"
            "npm" -> """[{"id":2,"name":"hello-world","package_type":"npm","version_count":1,"visibility":"private",
                "html_url":"https://github.com/users/octocat/packages/npm/package/hello-world","updated_at":"2026-01-05T10:00:00Z"}]"""
            else -> "[]"
        }
        "/users/octocat/packages/container/tools%2Fweb" -> CONTAINER
        "/users/octocat/packages/container/tools%2Fweb/versions" -> """[
            {"id":11,"name":"sha256:4b6a1f0c3e","updated_at":"2026-02-01T10:00:00Z","metadata":{"package_type":"container","container":{"tags":["2.1.0","2.1","latest"]}}},
            {"id":10,"name":"sha256:99aa1f0c3e","updated_at":"2026-01-01T10:00:00Z","metadata":{"package_type":"container","container":{"tags":[]}}}]"""
        else -> null
    }

    private companion object {
        const val CONTAINER = """{"id":1,"name":"tools/web","package_type":"container","version_count":2,"visibility":"public",
            "html_url":"https://github.com/users/octocat/packages/container/package/tools%2Fweb","updated_at":"2026-02-01T10:00:00Z",
            "repository":{"name":"tools","full_name":"octocat/tools"}}"""
    }
}
