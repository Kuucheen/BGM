package io.github.kuucheen.bettergithub.feature.code.find

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PathMatcherTest {
    private val paths = listOf("cmd/gh/main.go", "pkg/domain/list.go", "docs/main/readme.md", "internal/ghcmd/cmd.go", "pkg/cmd/pr/merge/merge.go", "evals/events/pull-after-merge.ts")

    @Test
    fun fileNamesCountMoreThanFolders() {
        assertEquals(listOf("cmd/gh/main.go", "docs/main/readme.md", "pkg/domain/list.go"), findPaths(paths, "main", 10).map { it.path })
        assertEquals("pkg/cmd/pr/merge/merge.go", findPaths(paths, "prmerge", 10).first().path)
    }

    @Test
    fun lettersMayBeSpreadButNotMissing() {
        assertEquals(listOf(8, 9, 17, 18, 19, 20, 21), positionsIn("pkg/cmd/pr/merge/merge.go", "PRmerge"))
        assertEquals(listOf(0, 9, 13), positionsIn("internal/ghcmd.go", "igd").sorted())
        assertNull(scorePath("cmd/gh/main.go", "mainx"))
        assertNull(scorePath("ab", "ba"))
    }
}
