package io.github.kuucheen.bettergithub.feature.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AccountInputTest {
    private val profile = ProfileForm(name = "Mona", bio = "Cat", website = "github.com", twitter = "github", hireable = true)

    @Test
    fun sendsOnlyWhatChanged() {
        assertEquals("{}", profile.copy(name = "Mona ", twitter = "https://x.com/github").changesFrom(profile).toString())
        assertEquals(
            """{"bio":"","location":"Bern","hireable":false}""",
            profile.copy(bio = "", location = " Bern", hireable = false).changesFrom(profile).toString(),
        )
        assertEquals("""{"twitter_username":null}""", profile.copy(twitter = "").changesFrom(profile).toString())
    }

    @Test
    fun findsTwitterHandles() {
        assertEquals("github", twitterHandle(" @github "))
        assertEquals("github", twitterHandle("https://x.com/github/?lang=en"))
        assertEquals("", twitterHandle(" "))
    }

    @Test
    fun checksEmailAddresses() {
        assertTrue(isEmailAddress(" mona@github.com "))
        assertFalse(isEmailAddress("mona@github"))
        assertFalse(isEmailAddress("mona github.com"))
        assertFalse(isEmailAddress("a@b@c.de"))
    }

    @Test
    fun completesProfileAddresses() {
        assertEquals("https://mastodon.social/@mona", profileAddress("mastodon.social/@mona"))
        assertEquals("https://bsky.app/profile/mona", profileAddress(" https://bsky.app/profile/mona "))
        assertNull(profileAddress("@mona"))
        assertNull(profileAddress(""))
        assertNull(profileAddress("ftp://example.com"))
    }
}
