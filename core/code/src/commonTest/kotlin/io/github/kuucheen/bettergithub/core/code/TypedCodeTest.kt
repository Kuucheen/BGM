package io.github.kuucheen.bettergithub.core.code

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import kotlin.test.Test
import kotlin.test.assertEquals

class TypedCodeTest {
    private val style = SpanStyle(Color.Red)
    private val code = ColoredCode("val a = 1 // b", listOf(range(0, 3), range(8, 9), range(10, 14)))

    @Test
    fun colorsBehindTheCursorMove() {
        assertEquals(listOf(range(0, 3), range(10, 11), range(12, 16)), code.movedTo("val abc = 1 // b"))
        assertEquals(listOf(range(0, 3), range(6, 7), range(8, 12)), code.movedTo("val = 1 // b"))
    }

    @Test
    fun colorsStayInsideTheText() {
        assertEquals(listOf(range(0, 3)), code.movedTo("val a = "))
        assertEquals(emptyList(), code.movedTo(""))
        assertEquals(listOf(range(0, 3), range(8, 9), range(10, 17)), code.movedTo("val a = 1 // xyzb"))
    }

    private fun range(start: Int, end: Int) = AnnotatedString.Range(style, start, end)
}
