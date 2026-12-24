package io.github.kuucheen.bettergithub.feature.issues.milestones

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate

class CalendarTest {
    @Test
    fun weeksStartOnMonday() {
        val weeks = weeksOf(LocalDate(2024, 2, 1))
        assertEquals(5, weeks.size)
        assertEquals(LocalDate(2024, 2, 1), weeks.first()[3])
        assertNull(weeks.first()[2])
        assertEquals(LocalDate(2024, 2, 29), weeks.last()[3])
        assertNull(weeks.last()[4])
    }

    @Test
    fun fullWeeksNeedNoPadding() {
        assertEquals(4, weeksOf(LocalDate(2027, 2, 1)).size)
    }

    @Test
    fun formatsDays() {
        assertEquals("March 5, 2026", formatDay(LocalDate(2026, 3, 5)))
    }
}
