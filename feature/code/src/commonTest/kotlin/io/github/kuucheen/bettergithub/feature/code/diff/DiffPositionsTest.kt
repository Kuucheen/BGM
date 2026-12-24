package io.github.kuucheen.bettergithub.feature.code.diff

import io.github.kuucheen.bettergithub.core.code.DiffSide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DiffPositionsTest {
    private val patch = "@@ -1,3 +1,3 @@\n a\n-b\n+c\n d\n@@ -10,1 +10,2 @@\n x\n+y"

    @Test
    fun countsLinesBelowTheFirstHunk() {
        assertEquals(1, positionOf(patch, DiffSide.Right, 1))
        assertEquals(2, positionOf(patch, DiffSide.Left, 2))
        assertEquals(3, positionOf(patch, DiffSide.Right, 2))
        assertEquals(7, positionOf(patch, DiffSide.Right, 11))
        assertNull(positionOf(patch, DiffSide.Right, 5))
    }

    @Test
    fun findsLinesOfPositions() {
        assertEquals(DiffSide.Left to 2, lineAt(patch, 2))
        assertEquals(DiffSide.Right to 11, lineAt(patch, 7))
        assertNull(lineAt(patch, 40))
    }
}
