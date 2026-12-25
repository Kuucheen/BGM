package io.github.kuucheen.bettergithub.feature.gists

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GistDraftTest {
    private val saved = GistDraft(
        description = "Notes",
        savedDescription = "Notes",
        files = listOf(
            DraftFile(0, "a.txt", "a", "a.txt", "a"),
            DraftFile(1, "b.txt", "b", "b.txt", "b"),
            DraftFile(2, "c.png", savedName = "c.png", isText = false),
        ),
    )

    private fun assertBody(expected: String, draft: GistDraft) = assertEquals(Json.parseToJsonElement(expected), draft.updateBody())

    @Test
    fun createsGist() {
        val draft = GistDraft("Hello ", isPublic = true, files = listOf(DraftFile(0, "hello.kt", "fun main() {}\n")))
        assertEquals(
            Json.parseToJsonElement("""{"description":"Hello","public":true,"files":{"hello.kt":{"content":"fun main() {}\n"}}}"""),
            draft.createBody(),
        )
    }

    @Test
    fun sendsOnlyWhatChanged() {
        assertFalse(saved.isChanged)
        val draft = saved.with(saved.files[0].copy(content = "A")).with(saved.files[1].copy(name = "d.txt")).withNewFile()
        val new = draft.files.last()
        assertBody(
            """{"description":"Notes","files":{"a.txt":{"content":"A"},"b.txt":{"filename":"d.txt"},"e.txt":{"content":"e"}}}""",
            draft.with(new.copy(name = "e.txt", content = "e")),
        )
    }

    @Test
    fun removesFiles() {
        val draft = saved.without(saved.files[1]).without(saved.files[2])
        assertTrue(draft.isChanged)
        assertBody("""{"description":"Notes","files":{"b.txt":null,"c.png":null}}""", draft)
    }

    @Test
    fun replacesRemovedFileWithNewOneOfTheSameName() {
        val draft = saved.without(saved.files[1]).withNewFile()
        assertBody(
            """{"description":"Notes","files":{"b.txt":{"content":"new"}}}""",
            draft.with(draft.files.last().copy(name = "b.txt", content = "new")),
        )
    }

    @Test
    fun namesOfRenamedFilesAreNotFreeYet() {
        val renamed = saved.with(saved.files[0].copy(name = "d.txt")).withNewFile()
        assertEquals("Filename has already been taken", renamed.problemWith(renamed.files.last().copy(name = "a.txt", content = "new")))
        val removed = saved.without(saved.files[1])
        assertEquals("Filename has already been taken", removed.problemWith(saved.files[0].copy(name = "b.txt")))
    }

    @Test
    fun findsProblems() {
        assertTrue(saved.isValid)
        val draft = saved.with(saved.files[0].copy(name = "b.txt ")).with(saved.files[1].copy(content = " "))
        assertEquals("Filename has already been taken", draft.problemWith(draft.files[0]))
        assertEquals("Filename has already been taken", draft.problemWith(draft.files[1]))
        assertEquals("Contents can't be empty", saved.problemWith(saved.files[1].copy(content = "")))
        assertEquals("Filename can't be empty", saved.problemWith(DraftFile(9, " ", "x")))
        assertNull(draft.problemWith(draft.files[2]))
        assertFalse(GistDraft(files = emptyList()).isValid)
    }
}
