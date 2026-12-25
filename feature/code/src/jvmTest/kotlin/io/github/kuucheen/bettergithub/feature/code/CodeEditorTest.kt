package io.github.kuucheen.bettergithub.feature.code

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextRange
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.screenTest
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.code.edit.CodeEditor
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class CodeEditorTest {
    /** Keyboards lose the word being typed and their suggestions whenever a text field starts a new session. */
    @Test
    fun typingKeepsTheConnectionToTheKeyboard() {
        val text = TextFieldState("\tval a = 1\n", TextRange.Zero)
        var sessions = 0
        val feature = Feature(module { }) {
            entry<Route.Explore> {
                InterceptPlatformTextInput({ request, next ->
                    sessions++
                    next.startInputMethod(request)
                }) { CodeEditor(text, "a.kt", wrapLines = false, matches = listOf(TextRange(1, 4))) }
            }
        }
        screenTest(Route.Explore, feature) {
            compose.onNode(hasSetTextAction()).performClick()
            listOf("fun ", "b() ", "= \"c\"\n").forEach {
                compose.onNode(hasSetTextAction()).performTextInput(it)
                waitForContent(settleMillis = 200)
            }
        }
        assertEquals("fun b() = \"c\"", text.text.lines().first { "fun" in it }.trim())
        assertEquals(1, sessions)
    }
}
