package io.github.kuucheen.bettergithub.feature.code.shared

import io.github.kuucheen.bettergithub.core.network.GitHubException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val MAX_PARALLEL = 2
private val COLLECT_TIME = 40.milliseconds

/**
 * Loads details for rows while they scroll into view, several at once.
 *
 * Failures are ignored: the details are an extra, and rows ask again when they come back into view.
 */
class BatchLoader<K, V : Any>(
    private val scope: CoroutineScope,
    private val batchSize: Int,
    private val load: suspend (List<K>) -> Map<K, V>,
) {
    private val _values = MutableStateFlow<Map<K, V>>(emptyMap())
    val values: StateFlow<Map<K, V>> = _values.asStateFlow()

    private val requested = mutableSetOf<K>()
    private val waiting = ArrayDeque<K>()
    private var workers = 0

    fun request(key: K) {
        if (!requested.add(key)) return
        waiting.addLast(key)
        if (workers < MAX_PARALLEL) work()
    }

    fun clear() {
        requested.clear()
        waiting.clear()
        _values.value = emptyMap()
    }

    private fun work() {
        workers++
        scope.launch {
            delay(COLLECT_TIME)
            while (waiting.isNotEmpty()) {
                // The latest requests come first, since they belong to what is on screen now.
                val batch = List(minOf(batchSize, waiting.size)) { waiting.removeLast() }
                try {
                    val loaded = load(batch)
                    _values.update { it + loaded }
                } catch (_: GitHubException) {
                    requested -= batch.toSet()
                    break
                }
            }
        }.invokeOnCompletion { workers-- }
    }
}
