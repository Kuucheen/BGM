package io.github.kuucheen.bettergithub.core.markup.editor

import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SuggestionsTest {
    private fun query(text: String) = EditorText(text).suggestionQuery()

    @Test
    fun triggersStartWords() {
        assertEquals(SuggestionQuery(SuggestionKind.People, 3, "mon"), query("Hi @mon"))
        assertEquals(SuggestionQuery(SuggestionKind.People, 0, ""), query("@"))
        assertEquals(SuggestionQuery(SuggestionKind.Issues, 7, "12"), query("Fixes (#12"))
        assertEquals(SuggestionQuery(SuggestionKind.Emoji, 0, "ta"), query(":ta"))
        assertEquals(SuggestionQuery(SuggestionKind.Emoji, 1, "+1"), query("(:+1"))
    }

    @Test
    fun otherUsesOfTheCharacters() {
        assertNull(query("me@example"))
        assertNull(query("a:tada"))
        assertNull(query("at 10:30"))
        assertNull(query(":t"))
        assertNull(query("@a b"))
        assertNull(query("`@Compos"))
        assertNull(query("```\n@Compos"))
        assertNull(EditorText("@abc", TextRange(1, 3)).suggestionQuery())
    }

    @Test
    fun acceptingReplacesWhatWasTyped() {
        val typed = EditorText("Hi @mo and", TextRange(6))
        assertEquals(EditorText("Hi @mona and", TextRange(8)), typed.accept(typed.suggestionQuery()!!, "@mona"))
        val atEnd = EditorText("#1")
        assertEquals(EditorText("#123 ", TextRange(5)), atEnd.accept(atEnd.suggestionQuery()!!, "#123"))
    }

    @Test
    fun emojiAreReadFromTheirAddress() {
        val base = "https://github.githubassets.com/images/icons/emoji"
        val emoji = emojiFrom(mapOf("+1" to "$base/unicode/1f44d.png?v8", "de" to "$base/unicode/1f1e9-1f1ea.png?v8", "octocat" to "$base/octocat.png?v8"))
        assertEquals(listOf("👍", "🇩🇪", null), emoji.map { it.characters })
    }

    @Test
    fun emojiThatStartWithTheQueryComeFirst() {
        val emoji = listOf("broken_heart", "heart_eyes", "heart", "tada").map { Emoji(it, "", null) }
        assertEquals(listOf("heart", "heart_eyes", "broken_heart"), emoji.matching("heart", 5).map { it.name })
    }

    @Test
    fun participantsComeFirstWithTheirPictures() {
        val merged = SuggestionSource.mergePeople(
            listOf(Suggestion.Person("Mona", null, null), Suggestion.Person("monty", null, null)),
            listOf(Suggestion.Person("monalisa", null, "2"), Suggestion.Person("mona", "Mona", "1")),
        )
        assertEquals(listOf("mona", "monty", "monalisa"), merged.map { (it as Suggestion.Person).login })
        assertEquals("1", (merged.first() as Suggestion.Person).avatarUrl)
    }
}
