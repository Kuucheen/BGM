package io.github.kuucheen.bettergithub.core.markup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.screenTest
import io.github.kuucheen.bettergithub.core.ui.Feature
import org.koin.dsl.module
import kotlin.test.Test

/** Anybody can write comments, so nothing in them may bring the app down. */
@OptIn(ExperimentalTestApi::class)
class HostileHtmlTest {
    private fun show(html: String) {
        val feature = Feature(module { }) {
            entry<Route.Stargazers> { Column(Modifier.verticalScroll(rememberScrollState())) { GitHubHtml("<p>Before</p>$html") } }
        }
        screenTest(Route.Stargazers(RepoId("cli", "cli")), feature) {
            compose.waitUntil(timeoutMillis = 20_000) { compose.onAllNodesWithText("Before").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Before").assertIsDisplayed()
        }
    }

    @Test
    fun deepNesting() = listOf("<div>", "<b>", "<ul><li>", "<blockquote>", "<details open>", "<table><tr><td>", "<a href='x'>", "<span>", "<dl><dd>").forEach {
        show("a $it".repeat(5_000) + "end")
    }

    @Test
    fun hugeImages() = listOf("width=10 height=999999999", "width=Infinity height=NaN", "width=1e30 height=1e30", "width=100% height=1e9").forEach {
        show("<p><img src='https://example.invalid/a.png' $it> text <img class=emoji src='https://example.invalid/b.png' $it></p>")
    }

    @Test
    fun hugeTables() {
        show("<table><tr>" + "<td colspan=1000 rowspan=1000>a</td>".repeat(500) + "</tr><tr><td>b</td></tr></table>")
        show("<table><tr>" + "<th>a long heading that needs much space</th>".repeat(2_000) + "</tr></table>")
    }

    @Test
    fun longLines() {
        show("<pre>" + "x".repeat(1_000_000) + "</pre><p>\uFFFC\uFFFC <img src='https://example.invalid/a.png'> \uFFFC</p><pre>\uFFFC</pre>")
        show("<p>" + "\t\n ".repeat(100_000) + "x".repeat(20_000) + "</p>")
    }
}
