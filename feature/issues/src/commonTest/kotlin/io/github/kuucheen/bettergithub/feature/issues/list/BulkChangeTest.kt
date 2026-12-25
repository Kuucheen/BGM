package io.github.kuucheen.bettergithub.feature.issues.list

import kotlin.test.Test
import kotlin.test.assertEquals

class BulkChangeTest {
    private fun List<String>.changed(from: List<String>, to: List<String>) = changed(from, to) { it }

    @Test
    fun keepsWhatTheIssuesDontShare() {
        assertEquals(listOf("wip", "docs"), listOf("bug", "wip").changed(from = listOf("bug"), to = listOf("docs")))
    }

    @Test
    fun addsNothingTwice() {
        assertEquals(listOf("docs"), listOf("docs").changed(from = emptyList(), to = listOf("docs")))
    }
}
