package io.github.kuucheen.bettergithub.feature.gists

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.feature.gists.graphql.GistQuery
import io.github.kuucheen.bettergithub.feature.gists.graphql.fragment.GistRow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlin.time.Instant

/** A gist in a list. [name] is the id from its address. */
@Immutable
data class GistSummary(
    val name: String,
    val title: String,
    val description: String?,
    val isPublic: Boolean,
    val owner: GistOwner,
    val createdAt: Instant,
    val updatedAt: Instant,
    val stars: Int,
    val forks: Int,
    val comments: Int,
    val fileCount: Int,
    val preview: GistPreview?,
)

@Immutable
data class GistOwner(val login: String, val avatarUrl: String?)

/** The beginning of the first file: some lines of [code], or an image. */
@Immutable
data class GistPreview(val code: String, val language: String?, val imageUrl: String?)

@Immutable
data class GistDetails(
    val nodeId: String,
    val name: String,
    val title: String,
    val description: String?,
    val webUrl: String,
    val isPublic: Boolean,
    val isFork: Boolean,
    val isMine: Boolean,
    val owner: GistOwner,
    val createdAt: Instant,
    val updatedAt: Instant,
    val stars: Int,
    val hasStarred: Boolean,
    val forks: Int,
    val comments: Int,
    val files: List<GistFile>,
) {
    val embedCode get() = "<script src=\"$webUrl.js\"></script>"

    /** Cloning works without the owner in the address. */
    val cloneUrl get() = webUrl.removeSuffix("${owner.login}/$name") + "$name.git"
}

/** A file of a gist. [text] is null for binary files, and only the beginning when [isTruncated]. */
@Immutable
data class GistFile(
    val name: String,
    val language: String?,
    val size: Int,
    val text: String?,
    val isTruncated: Boolean,
    val isImage: Boolean,
    val rawUrl: String,
) {
    val isMarkdown get() = language == "Markdown"
}

/** What the user did to a gist, so that lists showing it can follow. */
sealed interface GistChange {
    data object Saved : GistChange
    data class Deleted(val name: String) : GistChange
    data class Starred(val name: String, val starred: Boolean) : GistChange
}

/** Tells all open gist screens about changes made on one of them. */
class GistChanges {
    private val changes = MutableSharedFlow<GistChange>(extraBufferCapacity = 8)
    val flow: Flow<GistChange> = changes

    fun publish(change: GistChange) {
        changes.tryEmit(change)
    }
}

/** Gists without an owner are from the time when they could be created without signing in. */
internal val anonymousOwner = GistOwner("anonymous", null)

/** github.com calls gists by their first file, unless nobody gave it a name. */
internal fun gistTitle(firstFile: String?, name: String): String =
    firstFile?.takeUnless { it.matches(UNNAMED_FILE) } ?: "gist:$name"

private val UNNAMED_FILE = Regex("""gistfile\d+(\.\w+)?""")

/** The address with the owner in it, which [url] from the API lacks and raw files need. */
private fun webUrl(url: String, name: String, owner: GistOwner) = "${url.removeSuffix(name)}${owner.login}/$name"

private fun rawUrl(webUrl: String, encodedName: String?) = "$webUrl/raw/${encodedName.orEmpty()}"

internal fun GistRow.toSummary(): GistSummary {
    val owner = owner?.let { GistOwner(it.login, it.avatarUrl) } ?: anonymousOwner
    return GistSummary(
        name = name,
        title = gistTitle(files?.firstOrNull()?.name, name),
        description = description?.trim()?.ifEmpty { null },
        isPublic = isPublic,
        owner = owner,
        createdAt = createdAt,
        updatedAt = updatedAt,
        stars = stargazerCount,
        forks = forks.totalCount,
        comments = comments.totalCount,
        fileCount = files.orEmpty().size,
        preview = preview?.firstOrNull()?.let { file ->
            GistPreview(
                code = file.text.orEmpty().trimStart('\n', '\r').lineSequence().take(PREVIEW_LINES).joinToString("\n").trimEnd(),
                language = file.language?.name,
                imageUrl = if (file.isImage) rawUrl(webUrl(url, name, owner), file.encodedName) else null,
            )
        },
    )
}

private const val PREVIEW_LINES = 8

internal fun GistQuery.Gist.toDetails(viewer: String): GistDetails {
    val owner = owner?.let { GistOwner(it.login, it.avatarUrl) } ?: anonymousOwner
    val webUrl = webUrl(url, name, owner)
    return GistDetails(
        nodeId = id,
        name = name,
        title = gistTitle(files?.firstOrNull()?.name, name),
        description = description?.trim()?.ifEmpty { null },
        webUrl = webUrl,
        isPublic = isPublic,
        isFork = isFork,
        isMine = owner.login == viewer,
        owner = owner,
        createdAt = createdAt,
        updatedAt = updatedAt,
        stars = stargazerCount,
        hasStarred = viewerHasStarred,
        forks = forks.totalCount,
        comments = comments.totalCount,
        files = files.orEmpty().filterNotNull().map { file ->
            GistFile(
                name = file.name.orEmpty(),
                language = file.language?.name,
                size = file.size ?: 0,
                text = file.text,
                isTruncated = file.isTruncated,
                isImage = file.isImage,
                rawUrl = rawUrl(webUrl, file.encodedName),
            )
        },
    )
}
