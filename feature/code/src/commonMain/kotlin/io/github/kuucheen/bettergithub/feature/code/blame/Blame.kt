package io.github.kuucheen.bettergithub.feature.code.blame

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.code.graphql.BlameFileQuery
import io.github.kuucheen.bettergithub.feature.code.history.Person
import io.github.kuucheen.bettergithub.feature.code.history.toPerson
import io.github.kuucheen.bettergithub.feature.code.shared.Location
import io.github.kuucheen.bettergithub.feature.code.shared.RefResolver
import kotlin.time.Instant
import kotlinx.coroutines.flow.map

/** The commit that last changed the lines from [first] to [last]. [age] goes from 1, the newest, to 10. */
@Immutable
data class BlameRange(
    val first: Int,
    val last: Int,
    val age: Int,
    val sha: String,
    val headline: String,
    val date: Instant,
    val author: Person?,
    /** Null for the first commit of a repository. */
    val parent: String?,
)

@Immutable
data class Blame(val location: Location, val defaultBranch: String?, val commit: String, val text: String, val ranges: List<BlameRange>) {
    fun rangeAt(line: Int): BlameRange? {
        val index = ranges.binarySearch { if (it.last < line) -1 else if (it.first > line) 1 else 0 }
        return ranges.getOrNull(index)
    }
}

fun BlameFileQuery.Data.toBlame(location: Location): Blame {
    val repository = repository ?: throw GitHubException.NotFound()
    val commit = repository.`object`?.onCommit ?: throw GitHubException.NotFound("There is no branch, tag or commit named ${location.ref}.")
    val blob = commit.file?.`object`?.onBlob
        ?: throw GitHubException.NotFound("${location.path} doesn't exist in this version of the repository.")
    val text = blob.text
    if (blob.isBinary == true || blob.isTruncated || text == null) {
        throw GitHubException.Validation("GitHub can't tell who changed which lines of this file.")
    }
    return Blame(
        location = location,
        defaultBranch = repository.defaultBranchRef?.name,
        commit = commit.oid,
        text = text,
        ranges = commit.blame.ranges.map { range ->
            BlameRange(
                first = range.startingLine,
                last = range.endingLine,
                age = range.age,
                sha = range.commit.oid,
                headline = range.commit.messageHeadline,
                date = range.commit.committedDate,
                author = range.commit.author?.commitPerson?.toPerson(),
                parent = range.commit.parents.nodes?.firstOrNull()?.oid,
            )
        }.sortedBy { it.first },
    )
}

class BlameModel(start: Location, private val github: GitHubClient, private val resolver: RefResolver) : ScreenModel() {
    val blame: Loader<Blame> = loader {
        resolver.locate(start) { location ->
            github.cachedQuery(BlameFileQuery(location.repo.owner, location.repo.name, location.commitExpression, location.path))
                .map { Cached(it.value.toBlame(location), it.isFresh) }
        }
    }
}
