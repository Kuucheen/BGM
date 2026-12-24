package io.github.kuucheen.bettergithub.core.network

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.buffer
import okio.use

/**
 * Keeps the last response of each request on disk, so screens can show something immediately and offline.
 * Entries of different accounts are kept apart by their cache id.
 */
class ResponseCache(
    private val fileSystem: FileSystem,
    private val directory: Path,
    private val dispatcher: CoroutineDispatcher,
    private val maxBytes: Long = 64L * 1024 * 1024,
) {
    class Entry(val etag: String?, val body: String)

    suspend fun read(cacheId: String, key: String): Entry? = withContext(dispatcher) {
        try {
            val path = path(cacheId, key)
            if (!fileSystem.exists(path)) return@withContext null
            fileSystem.source(path).buffer().use { source ->
                val etag = source.readUtf8Line()?.ifEmpty { null }
                Entry(etag, source.readUtf8())
            }
        } catch (_: IOException) {
            null
        }
    }

    suspend fun write(cacheId: String, key: String, entry: Entry): Unit = withContext(dispatcher) {
        try {
            val path = path(cacheId, key)
            fileSystem.createDirectories(path.parent!!)
            // Written to a temporary file first, so readers never see half an entry.
            val temporary = path.parent!! / "${path.name}.${entry.hashCode()}.tmp"
            fileSystem.write(temporary) {
                writeUtf8(entry.etag.orEmpty()).writeByte('\n'.code)
                writeUtf8(entry.body)
            }
            fileSystem.atomicMove(temporary, path)
        } catch (_: IOException) {
            // A full disk must not break the app; the response is simply not cached.
        }
    }

    /** Removes everything cached for one account, for example on sign-out. */
    suspend fun clear(cacheId: String): Unit = withContext(dispatcher) {
        runCatching { fileSystem.deleteRecursively(directory / folder(cacheId)) }
    }

    suspend fun clearAll(): Unit = withContext(dispatcher) {
        runCatching { fileSystem.deleteRecursively(directory) }
    }

    suspend fun size(): Long = withContext(dispatcher) { files().sumOf { it.second } }

    /** Deletes the oldest entries once the cache is larger than [maxBytes]. */
    suspend fun trim(): Unit = withContext(dispatcher) {
        val files = files()
        var excess = files.sumOf { it.second } - maxBytes
        if (excess <= 0) return@withContext
        for ((path, size) in files.sortedBy { fileSystem.metadataOrNull(it.first)?.lastModifiedAtMillis ?: 0 }) {
            if (excess <= 0) break
            runCatching { fileSystem.delete(path) }
            excess -= size
        }
    }

    private fun files(): List<Pair<Path, Long>> = runCatching {
        if (!fileSystem.exists(directory)) return emptyList()
        fileSystem.listRecursively(directory).mapNotNull { path ->
            fileSystem.metadataOrNull(path)?.takeIf { it.isRegularFile }?.let { path to (it.size ?: 0) }
        }.toList()
    }.getOrDefault(emptyList())

    private fun path(cacheId: String, key: String): Path =
        directory / folder(cacheId) / key.encodeUtf8().sha256().hex()

    private fun folder(cacheId: String): String = cacheId.encodeUtf8().sha256().hex().take(16)
}
