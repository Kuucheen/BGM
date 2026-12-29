package io.github.kuucheen.bettergithub.core.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import kotlinx.coroutines.flow.collectLatest

/** Keeps the list position across navigation and scrolls to the top when the user taps the active tab again. */
@Composable
fun rememberTabListState(root: Route): LazyListState {
    val state = rememberLazyListState()
    val navigator = LocalNavigator.current
    LaunchedEffect(navigator, root, state) {
        navigator.tabReselections.collectLatest { if (it == root) state.animateScrollToItem(0) }
    }
    return state
}
