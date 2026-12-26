package io.github.kuucheen.bettergithub.core.markup.web

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.ViewModelStore
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PageKeeperTest {
    private class FakePage : PageView() {
        var isPaused = false
        override fun find(anchor: String) = Unit
        override fun pause() { isPaused = true }
        override fun resume() { isPaused = false }
        override fun load(page: String, address: String) = Unit
        override fun onClose() = Unit

        @Composable
        override fun Content(height: Dp, modifier: Modifier) = Unit
    }

    private val factory = PageFactory { FakePage() }

    private fun PageKeeper.show() = (open(isDark = true, factory) as FakePage).also { enter() }

    @Test
    fun pagesSurviveWhileAnotherScreenIsOpen() {
        val keeper = PageKeeper()
        val page = keeper.show()
        keeper.leave()
        assertTrue(page.isPaused)
        assertSame(page, keeper.show())
        assertFalse(page.isPaused)
    }

    @Test
    fun onlyTheLastPagesAreKept() {
        val keepers = List(PageKeeper.MAX_COVERED + 1) { PageKeeper() }
        val pages = keepers.map { keeper -> keeper.show().also { keeper.leave() } }
        assertFalse(pages.first().isWorking)
        assertTrue(pages.drop(1).all { it.isWorking })
        assertNotSame(pages.first(), keepers.first().show())
    }

    @Test
    fun closedScreensAndOtherThemesNeedNoPage() {
        val store = ViewModelStore()
        val keeper = PageKeeper().also { store.put("keeper", it) }
        val dark = keeper.show()
        val light = keeper.open(isDark = false, factory)!!
        assertFalse(dark.isWorking)
        store.clear()
        assertFalse(light.isWorking)
    }
}
