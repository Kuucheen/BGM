package io.github.kuucheen.bettergithub.feature.actions

import io.github.kuucheen.bettergithub.feature.actions.log.AnsiColor
import io.github.kuucheen.bettergithub.feature.actions.log.AnsiSpan
import io.github.kuucheen.bettergithub.feature.actions.log.AnsiStyle
import io.github.kuucheen.bettergithub.feature.actions.log.AnsiText
import io.github.kuucheen.bettergithub.feature.actions.log.paletteRgb
import io.github.kuucheen.bettergithub.feature.actions.log.parseAnsi
import kotlin.test.Test
import kotlin.test.assertEquals

class AnsiTest {
    private fun ansi(line: String) = parseAnsi(line.replace("^", "\u001B"))

    @Test
    fun plainTextStaysAsItIs() = assertEquals(AnsiText("a [0m b", emptyList()), ansi("a [0m b"))

    @Test
    fun readsColorsAndStyles() = assertEquals(
        AnsiText(
            "ok bold rest",
            listOf(
                AnsiSpan(0, 3, AnsiStyle(foreground = AnsiColor.Palette(2))),
                AnsiSpan(3, 8, AnsiStyle(foreground = AnsiColor.Palette(12), bold = true, underline = true)),
            ),
        ),
        ansi("^[32mok ^[1;4;94mbold ^[mrest"),
    )

    @Test
    fun readsExtendedColors() = assertEquals(
        listOf(
            AnsiSpan(0, 1, AnsiStyle(foreground = AnsiColor.Palette(208), bold = true)),
            AnsiSpan(1, 2, AnsiStyle(foreground = AnsiColor.Palette(208), background = AnsiColor.Rgb(0x0A14FF), bold = true)),
        ),
        ansi("^[38;5;208;1ma^[48;2;10;20;255mb^[0mc").spans,
    )

    @Test
    fun ignoresBrokenAndUnknownCodes() {
        assertEquals(AnsiText("abcd", emptyList()), ansi("a^[2Kb^[1Ac^[?25ld^["))
        assertEquals(AnsiText("a", emptyList()), ansi("a^[38;5"))
        assertEquals(AnsiText("a", emptyList()), ansi("^[38;5;999ma"))
    }

    @Test
    fun hyperlinksKeepTheirAddress() = assertEquals(
        AnsiText("see docs now", listOf(AnsiSpan(4, 8, AnsiStyle(link = "https://a.b/?x;y")))),
        ansi("see ^]8;;https://a.b/?x;y\u0007docs^]8;;\u0007 now"),
    )

    @Test
    fun onlyTheLastVersionOfAProgressBarIsShown() {
        assertEquals("100%", ansi("10%\r50%\r100%").text)
        assertEquals("100%", ansi("50%\r100%\r").text)
    }

    @Test
    fun paletteHasACubeAndGrays() = assertEquals(
        listOf(0x000000, 0x0000FF, 0xFF8700, 0xFFFFFF, 0x080808, 0xEEEEEE),
        listOf(16, 21, 208, 231, 232, 255).map(::paletteRgb),
    )
}
