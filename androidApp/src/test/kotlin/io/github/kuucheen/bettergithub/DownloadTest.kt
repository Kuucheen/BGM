package io.github.kuucheen.bettergithub

import android.app.Application
import android.app.DownloadManager
import android.net.Uri
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.sun.net.httpserver.HttpServer
import io.github.kuucheen.bettergithub.core.data.FileActions
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.Session
import io.github.kuucheen.bettergithub.core.network.SessionProvider
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.util.Collections
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.koin.mp.KoinPlatform
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The token goes to GitHub, and neither to the system's download manager nor to the servers GitHub redirects to. */
@RunWith(RobolectricTestRunner::class)
class DownloadTest {
    /** Robolectric doesn't run the initializers of libraries as Android does. */
    @get:Rule
    val workManager = object : ExternalResource() {
        override fun before() = WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext())
    }

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val tokens = Collections.synchronizedList(mutableListOf<String?>())
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val api = "http://127.0.0.1:${server.address.port}"
    private val downloads get() = shadowOf(app.getSystemService(DownloadManager::class.java))

    @Before
    fun start() {
        fun answer(path: String, status: Int, body: String = "", location: String? = null) = server.createContext(path) { exchange ->
            tokens += exchange.requestHeaders.getFirst("Authorization")
            if (location != null) exchange.responseHeaders.add("Location", location)
            exchange.sendResponseHeaders(status, body.length.toLong().takeIf { it > 0 } ?: -1)
            exchange.responseBody.use { it.write(body.encodeToByteArray()) }
        }
        answer("/file", 200, "Hello")
        answer("/moved", 301, location = "/archive")
        answer("/archive", 302, location = "https://codeload.example.com/signed?x=1")
        server.start()
        val session = Session(GitHubHost("https://github.com", api, "$api/graphql", api), "secret", "test")
        KoinPlatform.getKoin().loadModules(listOf(module { single { SessionProvider { session } } }))
    }

    @AfterTest
    fun stop() {
        server.stop(0)
        stopKoin()
    }

    private fun download(url: String, name: String) = KoinPlatform.getKoin().get<FileActions>().download(url, name)

    private fun waitUntil(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!condition() && System.currentTimeMillis() < end) Thread.sleep(20)
        assertTrue(condition())
    }

    @Test
    fun savesWhatGitHubAnswersDirectly() {
        val output = ByteArrayOutputStream()
        // Robolectric numbers new entries from 1.
        shadowOf(app.contentResolver).registerOutputStream(Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, "1"), output)
        download("$api/file", "hello.txt")
        waitUntil { output.toString() == "Hello" }
        assertEquals(listOf<String?>("Bearer secret"), tokens.toList())
        assertEquals(0, downloads.requestCount)
    }

    @Test
    fun handsOverSignedAddressesWithoutTheToken() {
        download("$api/moved", "C# notes.zip")
        waitUntil { downloads.requestCount == 1 }
        val request = shadowOf(downloads.getRequest(0))
        assertEquals("https://codeload.example.com/signed?x=1", request.uri.toString())
        assertEquals(emptyList(), request.requestHeaders.toList())
        assertEquals("C# notes.zip", request.destination.lastPathSegment)
        assertEquals(listOf<String?>("Bearer secret", "Bearer secret"), tokens.toList())
    }

    @Test
    fun otherServersNeverSeeTheToken() {
        download("https://raw.example.com/file", "file")
        waitUntil { downloads.requestCount == 1 }
        assertEquals(emptyList(), shadowOf(downloads.getRequest(0)).requestHeaders.toList())
        assertEquals(emptyList(), tokens.toList())
    }
}
