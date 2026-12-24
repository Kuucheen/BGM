package io.github.kuucheen.bettergithub.feature.code.shared

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filter

/** Tells screens further back that a commit was made in the app, so that they don't show old files. */
class RepoChanges {
    private val changed = MutableSharedFlow<RepoId>(extraBufferCapacity = 8)

    fun notify(repo: RepoId) {
        changed.tryEmit(repo)
    }

    fun of(repo: RepoId): Flow<RepoId> = changed.filter { it == repo }
}
