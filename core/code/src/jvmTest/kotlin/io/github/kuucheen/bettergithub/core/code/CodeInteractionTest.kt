package io.github.kuucheen.bettergithub.core.code

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.NativeClipboard
import androidx.compose.ui.platform.asAwtTransferable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.screenTest
import io.github.kuucheen.bettergithub.core.ui.Feature
import java.awt.datatransfer.DataFlavor
import kotlin.test.Test
import kotlin.test.assertEquals
import org.koin.dsl.module

@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class CodeInteractionTest {
    private val patch = "@@ -10,3 +10,4 @@\n a\n-b\n+c\n+d\n e\n@@ -30 +31 @@\n-f\n+g"
    private val file = DiffFile("a.kt", null, FileChange.Modified, 3, 2, patch)

    private fun show(content: @Composable () -> Unit, test: ScreenTestScope.() -> Unit) =
        screenTest(Route.Explore, Feature(module { }) { entry<Route.Explore> { content() } }) {
            waitForContent(settleMillis = 200)
            test()
        }

    @Test
    fun selectsLinesToCommentOn() {
        val comments = mutableListOf<DiffRange>()
        val options = DiffFileOptions(onComment = { side, start, end -> comments += DiffRange(side, start, end) })
        show({ LazyColumn { diffFile(file, options) } }) {
            compose.onNodeWithText("12").performClick()
            compose.onNodeWithText("10").performTouchInput {
                down(center)
                advanceEventTime(800)
                moveBy(Offset(0f, height * 1f))
                moveBy(Offset(0f, height * 2f))
                up()
            }
            // Dragging into another hunk keeps the last line that is possible.
            compose.onNodeWithText("13").performTouchInput {
                down(center)
                advanceEventTime(800)
                repeat(5) { moveBy(Offset(0f, height * 1f)) }
                up()
            }
        }
        val expected = listOf(DiffRange(DiffSide.Right, 12), DiffRange(DiffSide.Right, 10, 12), DiffRange(DiffSide.Right, 13))
        assertEquals(expected, comments)
    }

    @Test
    fun copiesLinesWithLineBreaks() {
        val clipboard = TestClipboard()
        show({ CompositionLocalProvider(LocalClipboard provides clipboard) { CodeView("val a = 1\nval b = 2\nval c = 3\n", "a.kt") } }) {
            compose.onNodeWithText("val a = 1", substring = true).performMouseInput {
                moveTo(Offset(0f, 5f))
                press()
                moveTo(Offset(0f, height * 1.5f))
                moveTo(Offset(0f, height * 2.5f))
                release()
            }
            compose.waitForIdle()
            compose.onNode(isRoot()).performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.C) } }
            compose.waitForIdle()
        }
        assertEquals("val a = 1\nval b = 2", clipboard.text)
    }

    @Test
    fun reportsClicksOnLineNumbersAndScrollsToSelectedLines() {
        val clicks = mutableListOf<Int>()
        val code = List(500) { "line" }.joinToString("\n")
        val content = @Composable {
            CodeView(code, "a.txt", selectedLines = 300..302, onLineClick = { clicks += it }, onLineLongClick = { clicks += -it })
        }
        show(content) {
            compose.onNodeWithText("300").performClick()
            compose.onNodeWithText("301").performTouchInput { longClick() }
        }
        assertEquals(listOf(300, -301), clicks)
    }

    private class TestClipboard : Clipboard {
        var text: String? = null
        override val nativeClipboard: NativeClipboard get() = error("Not available in tests")

        override suspend fun getClipEntry(): ClipEntry? = null

        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            text = clipEntry?.asAwtTransferable?.getTransferData(DataFlavor.stringFlavor) as String?
        }
    }
}
