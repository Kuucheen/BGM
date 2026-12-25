package io.github.kuucheen.bettergithub.core.markup.web

import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerThemes
import io.github.kuucheen.bettergithub.core.markup.html.LinkResolver
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.testing.isApiProxyRunning
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.Test

/** Writes READMEs as pages to `build/readmes`, where `tools/readme/compare.mjs` compares them with github.com. */
class ReadmePageLiveTest {
    private val repos = listOf(
        "Kuucheen/Kuucheen", "Kuucheen/PixelKit", "Kuucheen/KC-Checker", "Kuucheen/KC-Scraper", "Kuucheen/portfolio", "Kuucheen/gif-to-plymouth",
        "DenverCoder1/DenverCoder1", "anuraghazra/github-readme-stats", "facebook/react", "mermaid-js/mermaid", "sindresorhus/awesome",
        "github/docs", "primer/react", "charmbracelet/gum", "kylebutts/jive", "YYZhang2025/Stanford-CS231N",
    )

    @Test
    fun writePages() {
        if (!isApiProxyRunning()) return println("Skipped: start the proxy with `node tools/api-proxy.mjs` to run this test.")
        val folder = File("build/readmes").apply { mkdirs() }
        repos.forEach { repo ->
            val (owner, name) = repo.split("/")
            val links = LinkResolver(RepoId(owner, name))
            val html = load(repo)
            runBlocking {
                listOf(PrimerThemes.Dark, PrimerThemes.Light).forEach { colors ->
                    val page = buildPage(html, links, colors, PageParts.load(), isSmall = owner == name)
                    File(folder, "$owner~$name.${if (colors.isDark) "dark" else "light"}.html").writeText(page)
                }
            }
        }
    }

    private fun load(repo: String): String {
        val address = URI("http://127.0.0.1:8787/repos/$repo/readme")
        val request = HttpRequest.newBuilder(address).header("Accept", GitHubClient.ACCEPT_HTML).build()
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString()).body()
    }
}
