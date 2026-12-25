package io.github.kuucheen.bettergithub.feature.actions

import io.github.kuucheen.bettergithub.feature.actions.log.LineKind
import io.github.kuucheen.bettergithub.feature.actions.log.LogMatch
import io.github.kuucheen.bettergithub.feature.actions.log.LogSection
import io.github.kuucheen.bettergithub.feature.actions.log.LogText
import io.github.kuucheen.bettergithub.feature.actions.log.findInLogs
import io.github.kuucheen.bettergithub.feature.actions.log.FoldedLog
import io.github.kuucheen.bettergithub.feature.actions.log.visibleLines
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest

class LogTextTest {
    private fun log(vararg lines: String) = LogText.parse(
        lines.joinToString("\n") { "2026-12-23T22:12:34.4831720Z $it" }.encodeToByteArray(),
    )

    @Test
    fun separatesTimestampMarkerAndText() {
        val log = LogText.parse("\uFEFF2026-12-23T22:12:34.4831720Z ##[error]Process failed\r\n".encodeToByteArray())
        assertEquals(1, log.lineCount)
        val line = log.line(0)
        assertEquals(LineKind.Error, line.kind)
        assertEquals("Process failed", line.text)
        assertEquals("2026-12-23T22:12:34.4831720Z", line.timestamp)
        assertEquals(Instant.parse("2026-12-23T22:12:34Z").epochSeconds, log.epochSecond(0))
    }

    @Test
    fun recognizesAllMarkers() {
        val log = log(
            "##[group]Run tests", "[command]/usr/bin/git", "##[warning]Old", "##[notice]Hi", "##[debug]x", "##[endgroup]", "##[other]", "",
        )
        assertEquals(
            listOf(
                LineKind.Group, LineKind.Command, LineKind.Warning, LineKind.Notice, LineKind.Debug, LineKind.EndGroup, LineKind.Text,
                LineKind.Text,
            ),
            (0 until log.lineCount).map(log::kind),
        )
        assertEquals("##[other]", log.line(6).text)
        assertEquals("", log.line(7).text)
    }

    @Test
    fun linesWithoutTimestampContinueTheEntryAbove() {
        val stamp = "2026-12-23T22:12:34.4831720Z"
        val log = LogText.parse("$stamp ##[error]first\n##[group]second\n$stamp third\n$stamp ##[group]title\nrest".encodeToByteArray())
        assertEquals(listOf(LineKind.Error, LineKind.Error, LineKind.Text, LineKind.Group, LineKind.Text), (0 until 5).map(log::kind))
        assertEquals("##[group]second", log.line(1).text)
        assertEquals(listOf("Error: ", ""), listOf(log.line(0).prefix, log.line(1).prefix))
        assertNull(log.epochSecond(1))
        val section = LogSection(log)
        assertEquals(listOf(1, null, 2, 3, null), (0 until 5).map(section::number))
        assertEquals(3, section.lastNumber)
    }

    @Test
    fun emptyLogHasNoLines() = assertEquals(0, LogText.parse(ByteArray(0)).lineCount)

    @Test
    fun readsHugeLogs() {
        val line = "2026-12-23T22:12:34.4831720Z some output of a build\n".encodeToByteArray()
        val bytes = ByteArray(line.size * 300_000) { line[it % line.size] }
        val log = LogText.parse(bytes)
        assertEquals(300_000, log.lineCount)
        assertEquals("some output of a build", log.line(299_999).text)
    }

    @Test
    fun closedGroupsHideTheirLines() {
        val section = LogSection(log("before", "##[group]Run a", "hidden", "##[endgroup]", "between", "##[group]Run b", "last"))
        assertContentEquals(intArrayOf(0, 1, 4, 5), visibleLines(section, emptySet()))
        assertContentEquals(intArrayOf(0, 1, 2, 4, 5), visibleLines(section, setOf(1)))
    }

    @Test
    fun revealOpensTheGroupAroundALine() {
        val folded = FoldedLog(LogSection(log("##[group]Run a", "x", "##[endgroup]", "##[group]Run b", "##[error]y", "##[endgroup]", "z")))
        assertEquals(4, folded.firstError)
        assertEquals(2, folded.reveal(4))
        assertContentEquals(intArrayOf(0, 3, 4, 6), folded.visible)
        assertEquals(3, folded.reveal(6))
        folded.toggle(3)
        assertContentEquals(intArrayOf(0, 3, 6), folded.visible)
    }

    @Test
    fun searchIgnoresCaseAndEscapeCodes() = runTest {
        val section = LogSection(log("no", "\u001B[31mErr\u001B[0mor and error"))
        assertEquals(listOf(LogMatch(3, 1, 0), LogMatch(3, 1, 10)), findInLogs(mapOf(3 to section), "ERROR"))
        assertEquals(emptyList(), findInLogs(mapOf(3 to section), ""))
    }
}
