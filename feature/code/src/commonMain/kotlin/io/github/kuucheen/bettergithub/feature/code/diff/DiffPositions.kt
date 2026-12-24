package io.github.kuucheen.bettergithub.feature.code.diff

import io.github.kuucheen.bettergithub.core.code.DiffLineKind
import io.github.kuucheen.bettergithub.core.code.DiffSide
import io.github.kuucheen.bettergithub.core.code.parsePatch

/**
 * Comments on commits belong to a position in the patch: the number of lines below its first `@@` line.
 * Returns the position of [line], or null when the [patch] doesn't contain it.
 */
fun positionOf(patch: String, side: DiffSide, line: Int): Int? = parsePatch(patch).indexOfFirst {
    if (side == DiffSide.Left) it.kind == DiffLineKind.Deletion && it.oldLine == line else it.newLine == line
}.takeIf { it >= 0 }

/** The opposite of [positionOf]. */
fun lineAt(patch: String, position: Int): Pair<DiffSide, Int>? {
    val line = parsePatch(patch).getOrNull(position) ?: return null
    return line.newLine?.let { DiffSide.Right to it } ?: line.oldLine?.let { DiffSide.Left to it }
}
