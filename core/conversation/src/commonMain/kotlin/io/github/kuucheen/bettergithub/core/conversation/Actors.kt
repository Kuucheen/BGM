package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.ActorFields
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.ReviewerFields
import io.github.kuucheen.bettergithub.core.navigation.Navigator
import io.github.kuucheen.bettergithub.core.navigation.Route

enum class ActorKind { User, Bot, Organization, Team, Mannequin }

/** A person, bot or team that did something. For teams, [login] has the form `organization/team`. */
@Immutable
data class ActorUi(
    val id: String,
    val login: String,
    val name: String?,
    val avatarUrl: String?,
    val url: String,
    val kind: ActorKind = ActorKind.User,
) {
    /** Bots, organizations and teams have square avatars. */
    val hasSquareAvatar: Boolean get() = kind == ActorKind.Bot || kind == ActorKind.Organization || kind == ActorKind.Team

    /** Copilot acts through several bots, which github.com all calls "Copilot". */
    val displayName: String get() = if (kind == ActorKind.Bot && login.startsWith("copilot")) "Copilot" else login

    companion object {
        /** Stands in for deleted accounts, which GitHub returns as null. */
        val Ghost = ActorUi("", "ghost", "Deleted user", "https://avatars.githubusercontent.com/u/10137?v=4", "https://github.com/ghost")
    }
}

fun ActorFields.toUi() = ActorUi(
    id = onNode?.id.orEmpty(),
    login = login,
    name = (onUser?.name ?: onOrganization?.name)?.ifBlank { null },
    avatarUrl = smallAvatarUrl,
    url = url,
    kind = when (__typename) {
        "Bot" -> ActorKind.Bot
        "Organization" -> ActorKind.Organization
        "Mannequin" -> ActorKind.Mannequin
        else -> ActorKind.User
    },
)

/** The person or team, or null for a kind of reviewer this version of the app doesn't know. */
fun ReviewerFields.toUi(): ActorUi? = actorFields?.toUi()
    ?: onTeam?.let { ActorUi(it.id, it.combinedSlug, it.teamName, it.teamAvatarUrl, it.url, ActorKind.Team) }
    ?: onEnterpriseTeam?.let { ActorUi(it.id, it.combinedSlug, it.teamName, null, "", ActorKind.Team) }

/** Opens the profile of a person, or the page of a bot or team. */
fun Navigator.openActor(actor: ActorUi) = when (actor.kind) {
    ActorKind.User, ActorKind.Organization -> navigate(Route.User(actor.login))
    ActorKind.Team -> navigate(Route.Team(actor.login.substringBefore('/'), actor.login.substringAfter('/')))
    ActorKind.Bot, ActorKind.Mannequin -> openUrl(actor.url)
}
