package io.github.kuucheen.bettergithub.feature.profile.teams

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryPermission
import io.github.kuucheen.bettergithub.core.network.graphql.type.TeamPrivacy
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.TeamFields
import kotlinx.serialization.json.JsonObject

@Immutable
data class TeamItem(
    val id: String,
    val databaseId: Int?,
    val slug: String,
    val name: String,
    val description: String,
    val isSecret: Boolean,
    val memberCount: Int,
    val childCount: Int,
)

internal fun TeamFields.toItem() = TeamItem(
    id = id,
    databaseId = databaseId,
    slug = slug,
    name = name,
    description = description.orEmpty(),
    isSecret = privacy == TeamPrivacy.SECRET,
    memberCount = members.totalCount,
    childCount = childTeams.totalCount,
)

/** What can be entered about a team. */
data class TeamInput(val name: String = "", val description: String = "", val isSecret: Boolean = false, val notifies: Boolean = true) {
    fun body(parentId: Int? = null): JsonObject = jsonBody(
        "name" to name.trim(),
        "description" to description.trim(),
        "privacy" to if (isSecret) "secret" else "closed",
        "notification_setting" to if (notifies) "notifications_enabled" else "notifications_disabled",
        "parent_team_id" to parentId,
    )
}

/** A line of the tree of teams. */
@Immutable
data class TeamNode(val team: TeamItem, val depth: Int, val isOpen: Boolean, val isLoading: Boolean)

/** The [teams] with the children of all [open] ones below them. [children] has those loaded so far, by the id of their parent. */
internal fun teamTree(teams: List<TeamItem>, open: Set<String>, children: Map<String, List<TeamItem>>, depth: Int = 0): List<TeamNode> =
    teams.flatMap { team ->
        val isOpen = team.id in open
        val below = children[team.id]
        listOf(TeamNode(team, depth, isOpen, isLoading = isOpen && below == null)) +
            if (isOpen) teamTree(below.orEmpty(), open, children, depth + 1) else emptyList()
    }

/** Roles in a repository, from the least to the most access. [value] is their name in the REST API. */
enum class RepoRole(val title: String, val value: String, val permission: RepositoryPermission, val description: String) {
    Read("Read", "pull", RepositoryPermission.READ, "Can read and clone this repository, and comment on issues and pull requests."),
    Triage("Triage", "triage", RepositoryPermission.TRIAGE, "Can also manage issues and pull requests."),
    Write("Write", "push", RepositoryPermission.WRITE, "Can also push to this repository."),
    Maintain("Maintain", "maintain", RepositoryPermission.MAINTAIN, "Can also manage some repository settings."),
    Admin("Admin", "admin", RepositoryPermission.ADMIN, "Full access, including sensitive and destructive actions."),
}

@Composable
internal fun TeamDialog(
    title: String,
    confirmText: String,
    initial: TeamInput,
    canBeSecret: Boolean,
    onDismiss: () -> Unit,
    onSave: (TeamInput) -> Unit,
) {
    var input by remember { mutableStateOf(initial) }
    PrimerDialog(
        title = title,
        onDismiss = onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button(
                confirmText,
                {
                    onSave(input)
                    onDismiss()
                },
                variant = ButtonVariant.Primary,
                enabled = input.name.isNotBlank(),
            )
        },
    ) {
        FormField("Team name", required = true) { TextInput(input.name, { input = input.copy(name = it) }) }
        FormField("Description", hint = "What is this team all about?") { TextInput(input.description, { input = input.copy(description = it) }, minLines = 2) }
        if (canBeSecret) {
            CheckboxRow("Secret", input.isSecret, { input = input.copy(isSecret = it) }, description = "Only the members of the team can see it. Secret teams can't be nested.")
        }
        CheckboxRow("Notifications", input.notifies, { input = input.copy(notifies = it) }, description = "Everyone is notified when the team is @mentioned.")
    }
}
