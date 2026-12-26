package io.github.kuucheen.bettergithub.core.markup.web

import androidx.lifecycle.ViewModel

/**
 * Keeps the page of a screen while another screen covers it. Loading it again when the user comes back would take long enough
 * to leave a gap where the README was.
 */
internal class PageKeeper : ViewModel() {
    private var page: PageView? = null
    private var isDark = false

    /** The page from before if there still is one, or else a new one. */
    fun open(isDark: Boolean, factory: PageFactory): PageView? {
        page?.takeIf { it.isWorking && this.isDark == isDark }?.let { return it }
        page?.close()
        this.isDark = isDark
        return factory.create(isDark).also { page = it }
    }

    fun enter() {
        if (covered.remove(this)) page?.resume()
    }

    fun leave() {
        val page = page?.takeIf { it.isWorking } ?: return
        page.pause()
        covered += this
        if (covered.size > MAX_COVERED) covered.removeFirst().close()
    }

    override fun onCleared() {
        covered -= this
        close()
    }

    private fun close() {
        page?.close()
        page = null
    }

    internal companion object {
        /** Browsers need a lot of memory, so only the screens the user left last keep theirs. */
        const val MAX_COVERED = 3

        private val covered = ArrayDeque<PageKeeper>()
    }
}
