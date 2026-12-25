package io.github.kuucheen.bettergithub.feature.code.shared

import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull

/** What is loaded, without the older versions that are on screen while a newer one is on its way. */
fun <T : Any> Loader<T>.settled(): Flow<T> = state.mapNotNull { state -> (state as? LoadState.Loaded)?.takeIf { !it.refreshing }?.value }
