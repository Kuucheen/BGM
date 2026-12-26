package io.github.kuucheen.bettergithub.core.ui

import androidx.compose.ui.geometry.Size
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.IOException

class ImageSizesTest {
    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "image-sizes-test-${Random.nextLong()}"
    private val requests = mutableListOf<String>()

    private fun TestScope.sizes(): ImageSizes {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val engine = MockEngine.create {
            this.dispatcher = dispatcher
            addHandler { request ->
                val name = request.url.encodedPath.substringAfterLast('/')
                requests += name
                when (name) {
                    "slow" -> awaitCancellation()
                    "offline" -> throw IOException("No connection")
                    "missing" -> respondError(HttpStatusCode.NotFound)
                    else -> respond("""<svg width="90" height="20"></svg>""")
                }
            }
        }
        val cache = ResponseCache(FileSystem.SYSTEM, folder, dispatcher)
        return ImageSizes(HttpClient(engine), cache, CoroutineScope(backgroundScope.coroutineContext + dispatcher))
    }

    @Test
    fun imagesAreMeasuredOnce() = runTest {
        val sizes = sizes()
        assertNull(sizes.known("https://example.com/badge"))
        val badge = "https://example.com/badge"
        repeat(2) { sizes.measure(listOf(badge, "$badge#dark", "https://example.com/missing", "data:image/png,")) }
        assertEquals(Size(90f, 20f), sizes.known("https://example.com/badge"))
        assertEquals(listOf("badge", "missing"), requests)
    }

    @Test
    fun failuresAreTriedAgain() = runTest {
        val sizes = sizes()
        repeat(2) { sizes.measure(listOf("https://example.com/offline")) }
        assertEquals(listOf("offline", "offline"), requests)
    }

    @Test
    fun nobodyWaitsForSlowServers() = runTest {
        val sizes = sizes()
        sizes.measure(listOf("https://example.com/slow", "https://example.com/badge"), patience = 800.milliseconds)
        assertEquals(800, testScheduler.currentTime)
        assertEquals(Size(90f, 20f), sizes.known("https://example.com/badge"))
    }

    @Test
    fun sizesAreStillKnownTheNextTime() = runTest {
        val first = sizes()
        first.remember("https://private-user-images.githubusercontent.com/1/a.png?jwt=1", Size(800f, 600.5f))
        testScheduler.advanceTimeBy(3_000)
        testScheduler.runCurrent()
        val second = sizes()
        testScheduler.runCurrent()
        assertEquals(Size(800f, 600.5f), second.known("https://private-user-images.githubusercontent.com/1/a.png?jwt=2"))
    }
}
