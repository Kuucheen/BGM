package io.github.kuucheen.bettergithub.feature.releases

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filter

/** Tells screens further back that releases of a repository or packages of an account were changed, so that they don't show old ones. */
class ReleaseChanges {
    private val changed = MutableSharedFlow<String>(extraBufferCapacity = 8)

    fun notify(owner: String) {
        changed.tryEmit(owner)
    }

    fun of(owner: String): Flow<String> = changed.filter { it == owner }
}
