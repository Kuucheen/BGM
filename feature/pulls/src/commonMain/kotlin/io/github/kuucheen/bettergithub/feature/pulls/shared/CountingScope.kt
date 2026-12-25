package io.github.kuucheen.bettergithub.feature.pulls.shared

import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable

/** Counts the entries of a list while it is put together, because lists don't tell. */
class CountingScope(private val target: LazyListScope) : LazyListScope by target {
    var count = 0
        private set

    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) {
        count++
        target.item(key, contentType, content)
    }

    override fun items(count: Int, key: ((Int) -> Any)?, contentType: (Int) -> Any?, itemContent: @Composable LazyItemScope.(Int) -> Unit) {
        this.count += count
        target.items(count, key, contentType, itemContent)
    }

    override fun stickyHeader(key: Any?, contentType: Any?, content: @Composable LazyItemScope.(Int) -> Unit) {
        count++
        target.stickyHeader(key, contentType, content)
    }
}
