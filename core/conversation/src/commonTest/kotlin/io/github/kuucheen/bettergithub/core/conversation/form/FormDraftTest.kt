package io.github.kuucheen.bettergithub.core.conversation.form

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FormDraftTest {
    @Test
    fun restoresChoicesOnlyIfTheOptionsStillExist() {
        val field = FormElement.Field(
            "os", "OS", "", required = false, FormValue.Choice(emptySet()), FormInput.Dropdown(listOf("Linux", "macOS"), true),
        )
        assertEquals("0,1", FormValue.Choice(setOf(1, 0)).encode())
        assertEquals(FormValue.Choice(setOf(1)), field.decode("1,7"))
        assertNull(field.decode(""))
    }
}
