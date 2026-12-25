package io.github.kuucheen.bettergithub.feature.releases

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.github.kuucheen.bettergithub.core.network.Session
import io.github.kuucheen.bettergithub.feature.releases.edit.EditReleaseModel
import io.github.vinceglb.filekit.PlatformFile
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.content.TextContent
import io.ktor.http.encodedPath
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okio.FileSystem

@OptIn(ExperimentalCoroutinesApi::class)
class EditReleaseModelTest {
    private val requests = mutableListOf<String>()

    private val engine = MockEngine { request ->
        val body = (request.body as? TextContent)?.text.orEmpty()
        val isDraft = "\"draft\":true" in body
        requests += "${request.method.value} ${request.url.encodedPath}" + if (body.isEmpty()) "" else " draft=$isDraft"
        respond(
            if (request.url.host == "uploads.github.com") {
                """{"id":5,"name":"app.apk","size":3,"browser_download_url":""}"""
            } else {
                """{"id":7,"tag_name":"v1","target_commitish":"main","draft":$isDraft,
                    "upload_url":"https://uploads.github.com/repos/octo/app/releases/7/assets{?name,label}"}"""
            },
        )
    }

    private val client = GitHubClient(
        HttpClient(engine),
        ResponseCache(FileSystem.SYSTEM, FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "bettergithub-tests", Dispatchers.Unconfined),
    ) { Session(GitHubHost.GitHubCom, "token", "test") }

    private val model by lazy { EditReleaseModel(RepoId("octo", "app"), tag = null, client, ReleaseChanges()).apply { edit { it.copy(tag = "v1") } } }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(Dispatchers.Unconfined)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun releasesArePublishedAfterTheirFilesAreUploaded() {
        val file = File.createTempFile("app", ".apk").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        model.attach(listOf(PlatformFile(file)))
        saveAndWait()
        assertEquals(
            listOf(
                "POST /repos/octo/app/releases draft=true",
                "POST /repos/octo/app/releases/7/assets",
                "PATCH /repos/octo/app/releases/7 draft=false",
            ),
            requests,
        )
        file.delete()
    }

    @Test
    fun releasesWithoutFilesArePublishedAtOnce() {
        saveAndWait()
        assertEquals(listOf("POST /repos/octo/app/releases draft=false"), requests)
    }

    @Test
    fun filesThatAreGoneDoNotCrash() = runBlocking {
        model.attach(listOf(PlatformFile(File("gone.apk"))))
        model.save(asDraft = false)
        val message = withTimeout(5.seconds) { model.messages.first { "read" in it } }
        assertEquals("gone.apk can't be read any more. Remove it and attach it again.", message)
        assertEquals(listOf("POST /repos/octo/app/releases draft=true"), requests)
    }

    private fun saveAndWait() = runBlocking {
        model.save(asDraft = false)
        withTimeout(5.seconds) { model.saved.first { it != null } }
    }
}
