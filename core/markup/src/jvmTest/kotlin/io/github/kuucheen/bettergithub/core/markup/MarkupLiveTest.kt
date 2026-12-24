package io.github.kuucheen.bettergithub.core.markup

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import io.github.kuucheen.bettergithub.core.ui.Feature
import org.koin.compose.koinInject
import org.koin.dsl.module
import kotlin.test.Test

class MarkupLiveTest {
    /** Shows a README, scrolled to the section [startAt]. */
    private fun readme(startAt: Int = 0) = Feature(module { }) {
        entry<Route.Stargazers> { route ->
            val github = koinInject<GitHubClient>()
            val html by produceState<String?>(null) {
                value = github.getText("/repos/${route.repo}/readme", accept = GitHubClient.ACCEPT_HTML)
            }
            val document = html?.let { rememberHtmlDocument(it, route.repo) }
            val listState = rememberLazyListState()
            if (document == null) Spinner() else {
                LaunchedEffect(document) { listState.scrollToItem(startAt.coerceAtMost(document.size - 1)) }
                LazyColumn(state = listState, contentPadding = PaddingValues(vertical = 16.dp)) { gitHubHtml(document) }
            }
        }
    }

    private val sample = Feature(module { }) {
        entry<Route.Stargazers> { route ->
            val html = remember { checkNotNull(javaClass.getResource("/sample.html")).readText() }
            LazyColumn(contentPadding = PaddingValues(16.dp)) { item { GitHubHtml(html, repo = route.repo, onTaskToggle = { _, _ -> }) } }
        }
    }

    @OptIn(DelicateCoilApi::class)
    private fun shot(name: String, repo: RepoId, feature: Feature, theme: PrimerThemeName = PrimerThemeName.Dark, heightDp: Int = 891) {
        // The image loader of an earlier test uses a client that is closed by now.
        SingletonImageLoader.reset()
        liveScreenTest(Route.Stargazers(repo), feature, theme = theme, heightDp = heightDp) {
            waitForContent(settleMillis = 3_000)
            screenshot(name)
        }
    }

    @Test
    fun sampleDark() = shot("sample-dark", RepoId("cli", "cli"), sample, heightDp = 5_200)

    @Test
    fun sampleLight() = shot("sample-light", RepoId("cli", "cli"), sample, PrimerThemeName.Light, heightDp = 5_200)

    @Test
    fun readmeOfKotlin() = shot("readme-kotlin", RepoId("JetBrains", "kotlin"), readme(), heightDp = 2_400)

    @Test
    fun readmeOfReact() = shot("readme-react", RepoId("facebook", "react"), readme(), PrimerThemeName.Light, heightDp = 2_400)

    @Test
    fun readmeOfPrimer() = shot("readme-primer", RepoId("primer", "react"), readme(), heightDp = 1_600)

    @Test
    fun readmeOfAwesome() = shot("readme-awesome", RepoId("sindresorhus", "awesome"), readme(), heightDp = 1_600)
}
