package io.github.kuucheen.bettergithub.feature.issues.milestones

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.jsonBody
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/** What the user enters for a new or existing milestone. */
data class MilestoneInput(val title: String, val description: String, val dueOn: LocalDate?)

@Serializable
private data class MilestoneResponse(val number: Int)

/** Changes to milestones, which GitHub only offers in the REST API. */
class MilestoneApi(private val repo: RepoId, private val github: GitHubClient) {
    /** Returns the number of the new milestone. */
    suspend fun create(input: MilestoneInput): Int = github.post<MilestoneResponse>("/repos/$repo/milestones", input.toBody()).number

    suspend fun edit(number: Int, input: MilestoneInput) = github.patch<Unit>("/repos/$repo/milestones/$number", input.toBody())

    suspend fun setClosed(number: Int, closed: Boolean) =
        github.patch<Unit>("/repos/$repo/milestones/$number", jsonBody("state" to if (closed) "closed" else "open"))

    suspend fun delete(number: Int) = github.delete("/repos/$repo/milestones/$number")

    // GitHub only keeps the day. Noon belongs to the same one in every time zone it might use for that.
    private fun MilestoneInput.toBody(): JsonObject =
        jsonBody("title" to title, "description" to description, "due_on" to (dueOn?.let { "${it}T12:00:00Z" } ?: JsonNull))
}
