package io.github.kuucheen.bettergithub.feature.reposettings.actions

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class WeakeningTest {
    @Test
    fun askedOnlyWhenMoreActionsCanRun() {
        val selected = ActionsPermissions(enabled = true, allowedActions = "selected", shaPinningRequired = true)
        assertNotNull(selected.weakening(selected.copy(allowedActions = "all")))
        assertNotNull(selected.weakening(selected.copy(shaPinningRequired = false)))
        assertNull(selected.weakening(selected.copy(allowedActions = "local_only")))
        val list = SelectedActions(patternsAllowed = listOf("octo/*", "!octo/bad"))
        assertNotNull(list.weakening(list.copy(patternsAllowed = listOf("octo/*"))))
        assertNull(list.weakening(list.copy(patternsAllowed = listOf("!octo/bad"))))
    }

    @Test
    fun askedOnlyWhenWorkflowsMayDoMore() {
        val strict = WorkflowPermissions("read", canApprovePullRequestReviews = false)
        assertNotNull(strict.weakening(strict.copy(defaultWorkflowPermissions = "write")))
        assertNotNull(strict.weakening(strict.copy(canApprovePullRequestReviews = true)))
        assertNull(WorkflowPermissions("write", canApprovePullRequestReviews = true).weakening(strict))
        assertNotNull(PrivateForks(false).weakening(PrivateForks(true)))
        assertNotNull(ForkApproval("all_external_contributors").weakening("first_time_contributors"))
        assertNull(ForkApproval("first_time_contributors").weakening("all_external_contributors"))
        assertNotNull(OutsideAccess("organization").weakening("enterprise"))
        assertNull(OutsideAccess("enterprise").weakening("organization"))
    }

    /** Sending a guess could turn off a protection the app doesn't know. */
    @Test
    fun unknownShaPinningIsNotSent() =
        assertEquals("""{"enabled":true,"allowed_actions":"all"}""", ActionsPermissions(true, "all").toBody().toString())
}
