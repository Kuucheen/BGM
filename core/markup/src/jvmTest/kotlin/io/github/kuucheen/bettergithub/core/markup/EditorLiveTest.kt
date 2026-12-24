package io.github.kuucheen.bettergithub.core.markup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import io.github.kuucheen.bettergithub.core.ui.Feature
import org.koin.dsl.module
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class EditorLiveTest {
    private val editor = Feature(module { }) {
        entry<Route.Stargazers> { route ->
            var text by remember { mutableStateOf("") }
            Column(Modifier.padding(16.dp)) {
                MarkdownEditor(text, { text = it }, repo = route.repo, mentions = listOf("mislav", "williammartin"), suggestedLines = "val a = 1")
            }
        }
    }

    private fun ScreenTestScope.type(text: String) {
        compose.onNode(hasSetTextAction()).performTextInput(text)
        compose.waitForIdle()
    }

    private fun editorTest(theme: PrimerThemeName = PrimerThemeName.Dark, test: ScreenTestScope.() -> Unit) =
        liveScreenTest(Route.Stargazers(RepoId("cli", "cli")), editor, theme = theme, heightDp = 480, test = test)

    @Test
    fun suggestsPeople() = editorTest {
        listOf("- One", "\n", "cc @m").forEach { type(it) }
        waitForContent(settleMillis = 3_000)
        screenshot("editor-people")
        compose.onNodeWithText("mislav").performClick()
        compose.onNode(hasSetTextAction()).assertTextEquals("- One\n- cc @mislav ")
    }

    @Test
    fun suggestsIssues() = editorTest(PrimerThemeName.Light) {
        type("Like #auth")
        waitForContent(settleMillis = 3_000)
        screenshot("editor-issues")
    }

    @Test
    fun previews() = editorTest {
        type("Some text")
        compose.onNodeWithContentDescription("Bold").performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasText("Some **text**")).assertExists()
        compose.onNodeWithText("Preview").performClick()
        waitForContent(settleMillis = 2_000)
        screenshot("editor-preview")
    }
}
