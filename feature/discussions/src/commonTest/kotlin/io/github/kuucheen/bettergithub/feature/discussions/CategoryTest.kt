package io.github.kuucheen.bettergithub.feature.discussions

import kotlin.test.Test
import kotlin.test.assertEquals

class CategoryTest {
    @Test
    fun readsOrdinaryEmojis() {
        assertEquals(Emoji.Character("🎓"), parseEmoji("<div>🎓</div>"))
        assertEquals(Emoji.Character("⚠️"), parseEmoji("""<div><g-emoji class="g-emoji" alias="warning">⚠️</g-emoji></div>"""))
    }

    @Test
    fun readsEmojisThatOnlyExistOnGitHub() {
        val html = """<div><img class="emoji" title=":shipit:" src="https://github.githubassets.com/shipit.png" height="20"></div>"""
        assertEquals(Emoji.Image("https://github.githubassets.com/shipit.png"), parseEmoji(html))
    }
}
