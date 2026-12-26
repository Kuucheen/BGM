package io.github.kuucheen.bettergithub.core.ui

import androidx.compose.ui.geometry.Size
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.ktor.client.HttpClient
import io.ktor.client.plugins.retry
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import okio.ByteString.Companion.encodeUtf8

/**
 * Knows how large images are before they are loaded, so that their place can be kept free and nothing moves once they appear.
 * Sizes are in dp, as browsers show the images. They are kept on the device for the next time.
 */
class ImageSizes(private val http: HttpClient, private val cache: ResponseCache, private val scope: CoroutineScope) {
    private val sizes = MutableStateFlow<Map<String, Size>>(emptyMap())
    private val changes = Channel<Unit>(Channel.CONFLATED)

    /** Also holds what was measured in vain, so that nobody waits for it again. */
    private val measurements = mutableMapOf<String, Job>()
    private val lock = Mutex()
    private val connections = Semaphore(MAX_CONNECTIONS)

    private val restoring = scope.launch {
        val stored = cache.read(CACHE_ID, CACHE_KEY)?.body?.let(::parse).orEmpty()
        sizes.update { stored + it }
    }

    init {
        scope.launch {
            restoring.join()
            for (change in changes) {
                // Images rarely come alone.
                delay(SAVE_DELAY)
                cache.write(CACHE_ID, CACHE_KEY, ResponseCache.Entry(null, format(sizes.value)))
            }
        }
    }

    /** The size of the image at [url], if it was loaded or measured before. */
    fun known(url: String): Size? = sizes.value[keyOf(url)]

    /** Keeps the [size] an image turned out to have. */
    fun remember(url: String, size: Size) {
        val key = keyOf(url)
        if (sizes.value[key] == size) return
        // The last ones are the newest.
        sizes.update { old -> (old - key + (key to size)).let { if (it.size > MAX_SIZES) it.minus(it.keys.first()) else it } }
        changes.trySend(Unit)
    }

    /**
     * Makes the sizes of the images at [urls] [known] by loading only the start of the files. Doesn't wait longer than [patience],
     * but goes on in the background.
     */
    suspend fun measure(urls: Collection<String>, patience: Duration = Duration.INFINITE) {
        withTimeoutOrNull(patience) {
            restoring.join()
            val unknown = urls.filter { known(it) == null && WEB_ADDRESS.containsMatchIn(it) }.distinctBy(::keyOf)
            lock.withLock { unknown.map { url -> measurements.getOrPut(keyOf(url)) { scope.launch { measure(url) } } } }.joinAll()
        }
    }

    private suspend fun measure(url: String) {
        try {
            connections.withPermit { load(url) }?.let { remember(url, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Works perhaps the next time, for example once there is a connection.
            lock.withLock { measurements.remove(keyOf(url)) }
        }
    }

    private suspend fun load(url: String): Size? = http.prepareGet(url) {
        // Not every server cares, so the rest may have to be refused.
        header(HttpHeaders.Range, "bytes=0-${MAX_HEADER - 1}")
        retry { noRetry() }
    }.execute { response -> if (response.status.isSuccess()) response.bodyAsChannel().readSize() else null }

    private suspend fun ByteReadChannel.readSize(): Size? {
        val bytes = ByteArray(MAX_HEADER)
        var length = 0
        while (length < bytes.size) {
            val count = readAvailable(bytes, length, minOf(STEP, bytes.size - length))
            if (count < 0) break
            length += count
            imageSizeOf(bytes.copyOf(length))?.let { return it }
        }
        return null
    }

    private fun format(sizes: Map<String, Size>) = sizes.entries.joinToString("\n") { (key, size) -> "$key ${size.width} ${size.height}" }

    private fun parse(text: String): Map<String, Size> = text.lines().mapNotNull { line ->
        val parts = line.split(' ')
        val width = parts.getOrNull(1)?.toFloatOrNull() ?: return@mapNotNull null
        val height = parts.getOrNull(2)?.toFloatOrNull() ?: return@mapNotNull null
        parts.first() to Size(width, height)
    }.toMap()

    private companion object {
        const val CACHE_ID = "images"
        const val CACHE_KEY = "sizes"
        const val MAX_SIZES = 3_000
        const val MAX_CONNECTIONS = 12

        /** Photos can have a preview and color profiles in front of their size. */
        const val MAX_HEADER = 64 * 1024
        const val STEP = 4 * 1024
        val SAVE_DELAY = 2.seconds
        val WEB_ADDRESS = Regex("^https?://", RegexOption.IGNORE_CASE)

        /** These have a signature in their address that is different each time. */
        val SIGNED_ADDRESS = Regex("^https://(?:private-user-images|raw)\\.githubusercontent\\.com/")

        /** Short, and says nothing about which private images somebody looked at. */
        fun keyOf(url: String): String {
            val address = url.substringBefore('#')
            val lasting = if (SIGNED_ADDRESS.containsMatchIn(address)) address.substringBefore('?') else address
            return lasting.encodeUtf8().sha256().hex().take(16)
        }
    }
}
