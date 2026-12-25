package io.github.kuucheen.bettergithub.feature.issues.create

import io.github.kuucheen.bettergithub.core.conversation.form.FormElement
import io.github.kuucheen.bettergithub.core.conversation.form.FormValue
import io.github.kuucheen.bettergithub.core.conversation.form.YamlException
import io.github.kuucheen.bettergithub.core.conversation.form.errorFor
import io.github.kuucheen.bettergithub.core.conversation.form.toBody
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class IssueFormTest {
    private val form = IssueForm.parse(
        """
        name: Bug report
        description: Something is broken
        title: "[Bug]: "
        labels: bug, needs triage
        assignees: [octocat]
        type: Bug
        body:
          - type: markdown
            attributes:
              value: Thanks for taking the time!
          - type: input
            id: version
            attributes:
              label: Version
              placeholder: 1.2.3
            validations:
              required: true
          - type: textarea
            id: logs
            attributes:
              label: Logs
              render: shell
          - type: dropdown
            id: browsers
            attributes:
              label: Browsers
              multiple: true
              options:
                - Firefox
                - Chrome
                - Safari
          - type: dropdown
            id: channel
            attributes:
              label: Channel
              default: 1
              options: [beta, stable]
          - type: checkboxes
            attributes:
              label: Checklist
              options:
                - label: I searched for duplicates
                  required: true
                - label: I can send a pull request
        """.trimIndent(),
    )

    private fun field(id: String) = form.elements.filterIsInstance<FormElement.Field>().first { it.id == id }

    @Test
    fun readsTheHeader() {
        assertEquals("Bug report", form.name)
        assertEquals("[Bug]: ", form.title)
        assertEquals(listOf("bug", "needs triage"), form.labels)
        assertEquals(listOf("octocat"), form.assignees)
        assertEquals("Bug", form.type)
        assertEquals(FormElement.Markdown("Thanks for taking the time!"), form.elements.first())
        assertEquals(FormValue.Choice(setOf(1)), field("channel").initial)
    }

    @Test
    fun writesAnswersLikeTheWebsite() {
        val body = form.elements.toBody(
            mapOf(
                "version" to FormValue.Text(" 2.0 "),
                "logs" to FormValue.Text("$ run\nfailed\n"),
                "browsers" to FormValue.Choice(setOf(2, 0)),
                "field-5" to FormValue.Choice(setOf(0)),
            ),
        )
        assertEquals(
            """
            ### Version

            2.0

            ### Logs

            ```shell
            $ run
            failed
            ```

            ### Browsers

            Firefox, Safari

            ### Channel

            stable

            ### Checklist

            - [x] I searched for duplicates
            - [ ] I can send a pull request
            """.trimIndent(),
            body,
        )
        assertEquals("_No response_", form.elements.toBody(emptyMap()).split("\n\n")[3])
    }

    @Test
    fun checksRequiredFields() {
        assertNotNull(field("version").errorFor(FormValue.Text("  ")))
        assertNull(field("version").errorFor(FormValue.Text("1")))
        assertNull(field("logs").errorFor(FormValue.Text("")))
        assertNotNull(field("field-5").errorFor(FormValue.Choice(setOf(1))))
        assertNull(field("field-5").errorFor(FormValue.Choice(setOf(0))))
    }

    @Test
    fun rejectsOtherFiles() {
        assertFailsWith<YamlException> { IssueForm.parse("blank_issues_enabled: false\ncontact_links: []") }
        assertFailsWith<YamlException> { IssueForm.parse("name: x\nbody:\n  - type: hologram") }
    }
}
