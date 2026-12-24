package io.github.kuucheen.bettergithub.feature.releases.edit

import io.github.kuucheen.bettergithub.core.network.jsonBody
import kotlinx.serialization.json.JsonObject

/** What the form for a release contains. */
data class ReleaseForm(
    val tag: String = "",
    /** The branch or commit a new tag is put on. */
    val target: String? = null,
    val title: String = "",
    val notes: String = "",
    val isPrerelease: Boolean = false,
    /** Null leaves it to GitHub, which is how an existing release keeps its state. */
    val isLatest: Boolean? = null,
    val discussionCategory: String? = null,
) {
    /** GitHub refuses drafts and pre-releases as the latest release, and drafts with a discussion. */
    fun toRequest(asDraft: Boolean): JsonObject = jsonBody(
        "tag_name" to tag,
        "target_commitish" to target,
        "name" to title.trim(),
        "body" to notes,
        "draft" to asDraft,
        "prerelease" to isPrerelease,
        "make_latest" to if (asDraft) null else if (isPrerelease) "false" else isLatest?.toString(),
        "discussion_category_name" to discussionCategory.takeIf { !asDraft },
    )
}
