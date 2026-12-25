package io.github.kuucheen.bettergithub.feature.pulls.create

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.navigation.RepoId

/** One end of a new pull request: a branch of a repository or of one of its forks. */
@Immutable
data class PullSide(val repo: RepoId, val branch: String) {
    /** How GitHub names this branch in a comparison that belongs to [home]. */
    fun nameIn(home: RepoId): String = when {
        repo == home -> branch
        repo.name == home.name -> "${repo.owner}:$branch"
        else -> "${repo.owner}:${repo.name}:$branch"
    }

    companion object {
        /** Reads `main`, `octocat:main` and `octocat:hello-world:main`. */
        fun parse(text: String, home: RepoId): PullSide {
            val parts = text.split(':', limit = 3)
            return when (parts.size) {
                1 -> PullSide(home, text)
                2 -> PullSide(RepoId(parts[0], home.name), parts[1])
                else -> PullSide(RepoId(parts[0], parts[1]), parts[2])
            }
        }
    }
}
