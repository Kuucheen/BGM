package io.github.kuucheen.bettergithub.feature.insights.shared

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

/** Something known about an alert or advisory: a label on the left, the value on the right. */
internal class Fact(val label: String, val value: String, val monospace: Boolean = false, val onClick: (() -> Unit)? = null)

/** The [facts] in a box below each other. */
@Composable
internal fun FactBox(title: String?, facts: List<Fact>, modifier: Modifier = Modifier) {
    if (facts.isEmpty()) return
    BorderBox(modifier, header = title?.let { { Text(it) } }) {
        facts.forEachIndexed { index, fact ->
            if (index > 0) Divider()
            FactRow(fact)
        }
    }
}

@Composable
private fun FactRow(fact: Fact) {
    val colors = PrimerTheme.colors.foreground
    Row(
        Modifier.fillMaxWidth().clickable(enabled = fact.onClick != null) { fact.onClick?.invoke() }.padding(
            horizontal = 16.dp, vertical = 12.dp,
        ),
        Arrangement.spacedBy(12.dp),
    ) {
        Text(fact.label, Modifier.width(124.dp).alignByBaseline(), color = colors.muted)
        Text(
            fact.value,
            Modifier.weight(1f).alignByBaseline(),
            style = if (fact.monospace) PrimerTheme.typography.codeBlock else PrimerTheme.typography.bodyMedium,
            color = if (fact.onClick != null) colors.link else colors.default,
        )
        if (fact.onClick != null) Octicon(Octicons.ChevronRight16, null, Modifier.align(Alignment.CenterVertically), tint = colors.muted)
    }
}

/** A heading within a page, followed by its [content]. */
@Composable
internal fun Section(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Text(title, style = PrimerTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        content()
    }
}
