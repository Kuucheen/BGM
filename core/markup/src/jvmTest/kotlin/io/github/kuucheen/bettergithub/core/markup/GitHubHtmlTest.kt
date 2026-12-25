package io.github.kuucheen.bettergithub.core.markup

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.screenTest
import io.github.kuucheen.bettergithub.core.ui.Feature
import kotlinx.coroutines.launch
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class GitHubHtmlTest {
    private val repo = RepoId("cli", "cli")

    private fun show(content: @Composable () -> Unit, test: ScreenTestScope.() -> Unit) =
        screenTest(Route.Stargazers(repo), Feature(module { }) { entry<Route.Stargazers> { content() } }, test = test)

    @Test
    fun tasksReportTheirPosition() {
        val toggled = mutableListOf<Pair<Int, Boolean>>()
        val html = """<ul class="contains-task-list"><li class="task-list-item"><input type="checkbox" class="task-list-item-checkbox"> A</li>
            <li class="task-list-item"><input type="checkbox" class="task-list-item-checkbox" checked=""> B</li></ul>"""
        show({ GitHubHtml(html, onTaskToggle = { index, checked -> toggled += index to checked }) }) {
            compose.onNodeWithContentDescription("Completed task").performClick()
            compose.onNodeWithContentDescription("Incomplete task").performClick()
            assertEquals(listOf(1 to false, 0 to true), toggled)
        }
    }

    @Test
    fun detailsOpenOnTap() {
        show({ GitHubHtml("<details><summary>More</summary><p>Hidden</p></details>") }) {
            compose.onNodeWithText("Hidden").assertDoesNotExist()
            compose.onNodeWithText("More").performClick()
            compose.onNodeWithText("Hidden").assertIsDisplayed()
        }
    }

    @Test
    fun imagesInTablesKeepTheirSize() {
        val image = """<a href="https://example.com/"><img src="https://example.com/a.svg" alt="Minor" width="16" height="16"></a>"""
        show({ GitHubHtml("<table><tr><td>$image</td><td>${"A long description. ".repeat(20)}</td></tr></table>") }) {
            compose.onNodeWithContentDescription("Minor", useUnmergedTree = true).assertWidthIsEqualTo(16.dp)
        }
    }

    @Test
    fun linksOpenInTheApp() {
        show({ GitHubHtml("""<p><a href="docs/README.md">Documentation</a></p>""", repo = repo, ref = "trunk") }) {
            compose.onNodeWithText("Documentation").performTouchInput { click(Offset(20f, height / 2f)) }
            assertEquals(2, navigator.stack.size)
        }
    }

    @Test
    fun linksInsideADocumentScroll() {
        val html = """<p><a href="#end">Down</a></p>""" + "<p>Text</p>".repeat(100) +
            """<div class="markdown-heading"><h2>End</h2><a id="user-content-end" class="anchor" href="#end"></a></div>"""
        show({
            val state = rememberLazyListState()
            val scope = rememberCoroutineScope()
            val document = rememberHtmlDocument(html)
            LazyColumn(state = state) {
                if (document != null) gitHubHtml(document, onAnchorClick = { scope.launch { state.scrollToItem(it) } })
            }
        }) {
            compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodesWithText("Down").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("End").assertDoesNotExist()
            compose.onNodeWithText("Down").performTouchInput { click(Offset(20f, height / 2f)) }
            compose.waitForIdle()
            compose.onNodeWithText("End").assertIsDisplayed()
        }
    }
}
