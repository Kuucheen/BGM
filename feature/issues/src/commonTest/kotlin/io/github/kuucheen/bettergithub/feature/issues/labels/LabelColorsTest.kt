package io.github.kuucheen.bettergithub.feature.issues.labels

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class LabelColorsTest {
    @Test
    fun understandsTheUsualWaysToWriteColors() {
        assertEquals("d73a4a", parseLabelColor(" #D73A4A "))
        assertEquals("ffaa00", parseLabelColor("fa0"))
        assertNull(parseLabelColor("#d73a4"))
        assertNull(parseLabelColor("orange"))
        assertNull(parseLabelColor(""))
    }

    @Test
    fun randomColorsAreValid() {
        val random = Random(1)
        repeat(100) { assertNotNull(parseLabelColor(randomLabelColor(random))) }
    }
}
