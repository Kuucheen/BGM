package io.github.kuucheen.bettergithub.core.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class ResponseCacheTest {
    @Test
    fun entriesSurviveUnchanged() = runTest {
        val cache = temporaryCache()
        cache.write("a", "key", ResponseCache.Entry("W/\"1\"", "first\nsecond\r\nthird"))
        cache.write("a", "untagged", ResponseCache.Entry(null, "\nstarts empty"))
        val entry = assertNotNull(cache.read("a", "key"))
        assertEquals("W/\"1\"" to "first\nsecond\r\nthird", entry.etag to entry.body)
        val untagged = assertNotNull(cache.read("a", "untagged"))
        assertEquals(null to "\nstarts empty", untagged.etag to untagged.body)
        assertNull(cache.read("a", "unknown"))
    }

    @Test
    fun signingOutOnlyClearsOneAccount() = runTest {
        val cache = temporaryCache()
        cache.write("a", "key", ResponseCache.Entry(null, "a"))
        cache.write("b", "key", ResponseCache.Entry(null, "b"))
        cache.clear("a")
        assertNull(cache.read("a", "key"))
        assertEquals("b", cache.read("b", "key")?.body)
        cache.clearAll()
        assertEquals(0, cache.size())
    }

    @Test
    fun trimmingFreesOnlyWhatIsNecessary() = runTest {
        val cache = temporaryCache(maxBytes = 250)
        repeat(4) { cache.write("a", "$it", ResponseCache.Entry(null, "x".repeat(99))) }
        assertEquals(400, cache.size())
        cache.trim()
        assertEquals(200, cache.size())
        assertTrue((0..3).count { cache.read("a", "$it") != null } == 2)
    }

    @Test
    fun recentAnswersAreForgottenWithTheStoredOnes() = runTest {
        val cache = temporaryCache()
        listOf("a", "b").forEach { cache.remember(it, "key", String::class, "value") }
        assertEquals("value", cache.recall("a", "key", String::class))
        assertNull(cache.recall("a", "key", Int::class))
        cache.clear("a")
        assertNull(cache.recall("a", "key", String::class))
        assertEquals("value", cache.recall("b", "key", String::class))
        cache.write("b", "key", ResponseCache.Entry(null, "newer"))
        assertNull(cache.recall("b", "key", String::class))
    }

    @Test
    fun onlySomeAnswersAreKeptInMemory() = runTest {
        val cache = temporaryCache()
        repeat(100) { cache.remember("a", "$it", Int::class, it) }
        assertNull(cache.recall("a", "0", Int::class))
        assertEquals(99, cache.recall("a", "99", Int::class))
    }
}
