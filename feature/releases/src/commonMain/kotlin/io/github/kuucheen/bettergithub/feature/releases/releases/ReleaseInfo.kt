package io.github.kuucheen.bettergithub.feature.releases.releases

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Reaction
import io.github.kuucheen.bettergithub.core.ui.ReactionCount
import io.github.kuucheen.bettergithub.core.ui.toggled
import io.github.kuucheen.bettergithub.feature.releases.graphql.AddReleaseReactionMutation
import io.github.kuucheen.bettergithub.feature.releases.graphql.ReleaseByTagQuery
import io.github.kuucheen.bettergithub.feature.releases.graphql.ReleasesQuery
import io.github.kuucheen.bettergithub.feature.releases.graphql.RemoveReleaseReactionMutation
import io.github.kuucheen.bettergithub.feature.releases.graphql.fragment.ReleaseFields
import kotlin.time.Instant
import kotlinx.serialization.Serializable

@Immutable
data class Person(val login: String, val avatarUrl: String)

@Immutable
data class ReleaseInfo(
    val id: String,
    /** The id used by REST. */
    val databaseId: Int?,
    val title: String,
    val tag: String,
    val url: String,
    val isDraft: Boolean,
    val isPrerelease: Boolean,
    val isLatest: Boolean,
    val isImmutable: Boolean,
    val date: Instant,
    val html: String,
    val author: Person?,
    val commit: String?,
    val shortCommit: String?,
    val isVerified: Boolean,
    val assetCount: Int,
    val contributors: List<Person>,
    val contributorCount: Int,
    val reactions: List<ReactionCount>,
    val canReact: Boolean,
)

internal fun ReleaseFields.toInfo() = ReleaseInfo(
    id = id,
    databaseId = databaseId,
    title = name?.ifBlank { null } ?: tagName,
    tag = tagName,
    url = url,
    isDraft = isDraft,
    isPrerelease = isPrerelease,
    isLatest = isLatest,
    isImmutable = immutable,
    date = publishedAt ?: createdAt,
    html = descriptionHTML.orEmpty(),
    author = author?.let { Person(it.login, it.avatarUrl) },
    commit = tagCommit?.oid,
    shortCommit = tagCommit?.abbreviatedOid,
    isVerified = tagCommit?.signature?.isValid == true,
    assetCount = releaseAssets.totalCount,
    contributors = mentions?.nodes.orEmpty().mapNotNull { user -> user?.let { Person(it.login, it.avatarUrl) } },
    contributorCount = mentions?.totalCount ?: 0,
    reactions = reactionGroups.orEmpty().mapNotNull { group ->
        Reaction.entries.firstOrNull { it.content == group.content }?.let {
            ReactionCount(
                it, group.reactors.totalCount, group.viewerHasReacted,
            )
        }
    },
    canReact = viewerCanReact,
)

/** A file attached to a release. */
@Serializable
data class Asset(
    val id: Long,
    val name: String,
    val size: Long,
    val downloadCount: Int = 0,
    val digest: String? = null,
    val browserDownloadUrl: String,
    /** Anything but `uploaded` is what is left of an upload that broke off. */
    val state: String = "uploaded",
)

/** What only REST knows about a release: its files, its source text and its discussion. */
@Serializable
data class ReleaseFiles(
    val id: Long,
    val tagName: String,
    val targetCommitish: String,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val uploadUrl: String,
    val discussionUrl: String? = null,
    val assets: List<Asset> = emptyList(),
)

private const val DRAFTS_TO_SEARCH = 30

/** The release of a tag, or null if the tag has none. Drafts aren't connected to their tag yet, so they are searched by name. */
internal suspend fun GitHubClient.findRelease(repo: RepoId, tag: String): ReleaseInfo? {
    query(ReleaseByTagQuery(repo.owner, repo.name, tag)).repository?.release?.let { return it.releaseFields.toInfo() }
    val recent = query(ReleasesQuery(repo.owner, repo.name, DRAFTS_TO_SEARCH, after = null)).repository?.releases?.nodes.orEmpty()
    return recent.mapNotNull { it?.releaseFields?.toInfo() }.firstOrNull { it.isDraft && it.tag == tag }
}

internal fun ReleaseInfo.toggled(reaction: Reaction): ReleaseInfo = copy(reactions = reactions.toggled(reaction))

/** Adds the reaction, or takes it back if [release] already has one from the user. */
internal suspend fun GitHubClient.toggleReaction(release: ReleaseInfo, reaction: Reaction) {
    val hasReacted = release.reactions.any { it.reaction == reaction && it.viewerHasReacted }
    if (hasReacted) mutate(
        RemoveReleaseReactionMutation(release.id, reaction.content),
    ) else mutate(AddReleaseReactionMutation(release.id, reaction.content))
}
