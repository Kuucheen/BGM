package io.github.kuucheen.bettergithub.feature.gists

import kotlin.test.Test
import kotlin.test.assertEquals

class QuoteTest {
    @Test
    fun quotesEveryLineAndLeavesRoomForTheAnswer() {
        assertEquals("> One\n>\n> Two\n\n", quoted("One\n\nTwo\n"))
    }
}
