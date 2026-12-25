package io.github.kuucheen.bettergithub.core.conversation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class EventSentenceTest {
    private val octocat = ActorUi("U_1", "octocat", null, null, "")
    private val hubot = ActorUi("U_2", "hubot", null, null, "")

    private fun sentence(added: List<ActorUi>, actor: ActorUi?) = sentence(TimelineChange.Assignees(added, emptyList()), actor)

    private fun sentence(change: TimelineChange, actor: ActorUi?) = TimelineEntry
        .Event("E_1", Instant.fromEpochSeconds(0), actor, change).sentence()
        .joinToString("") { if (it is EventText.Actor) it.actor.login else (it as EventText.Plain).text }

    @Test
    fun tellsApartWhoAssignedWhom() {
        assertEquals("self-assigned this", sentence(listOf(octocat), octocat))
        assertEquals("assigned octocat and hubot", sentence(listOf(octocat, hubot), hubot))
    }

    @Test
    fun namesTeamsThatTheViewerCannotSee() {
        val change = TimelineChange.ReviewRequests(listOf(ActorUi.Ghost, octocat), emptyList())
        assertEquals("requested reviews from a team and octocat", sentence(change, hubot))
    }

    @Test
    fun deletedAccountsAreNotTheSamePerson() {
        assertEquals("assigned ghost", sentence(listOf(ActorUi.Ghost), ActorUi.Ghost))
        assertEquals("assigned octocat and hubot", sentence(listOf(octocat, hubot), null))
    }
}
