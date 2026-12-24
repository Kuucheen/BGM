package io.github.kuucheen.bettergithub.core.code

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme

/** Summary line such as `Showing 3 changed files with 10 additions and 2 deletions`. */
@Composable
fun DiffSummary(files: Int, additions: Int, deletions: Int) {
    val bold = SpanStyle(fontWeight = FontWeight.SemiBold)
    val text = buildAnnotatedString {
        append("Showing ")
        withStyle(bold) { append(plural(files, "changed file")) }
        append(" with ")
        withStyle(bold) { append(plural(additions, "addition")) }
        append(" and ")
        withStyle(bold) { append(plural(deletions, "deletion")) }
        append(".")
    }
    Text(text, color = PrimerTheme.colors.foreground.default, style = PrimerTheme.typography.bodyMedium)
}

/** The numbers of added and deleted lines, and the five little squares that show their ratio. */
@Composable
fun DiffStat(additions: Int, deletions: Int) {
    val colors = PrimerTheme.colors
    val description = "${plural(additions, "addition")} and ${plural(deletions, "deletion")}"
    Row(
        modifier = Modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val style = PrimerTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold)
        Text("+${formatNumber(additions)}", color = colors.foreground.success, style = style)
        Text("−${formatNumber(deletions)}", color = colors.foreground.danger, style = style)
        Row(Modifier.padding(start = 2.dp), Arrangement.spacedBy(1.dp)) {
            val squares = diffSquares(additions, deletions)
            repeat(SQUARES) {
                val color = when {
                    it < squares.first -> colors.background.successEmphasis
                    it < squares.first + squares.second -> colors.background.dangerEmphasis
                    else -> colors.background.neutralMuted
                }
                Spacer(Modifier.size(8.dp).background(color))
            }
        }
    }
}

private const val SQUARES = 5

/** How many squares are green and how many red. The rest is gray. */
internal fun diffSquares(additions: Int, deletions: Int): Pair<Int, Int> {
    val total = additions + deletions
    if (total <= SQUARES) return additions to deletions
    val green = (additions.toLong() * SQUARES / total).toInt()
    val red = (deletions.toLong() * SQUARES / total).toInt()
    return green.coerceAtLeast(if (additions > 0) 1 else 0) to red.coerceAtLeast(if (deletions > 0) 1 else 0)
}
