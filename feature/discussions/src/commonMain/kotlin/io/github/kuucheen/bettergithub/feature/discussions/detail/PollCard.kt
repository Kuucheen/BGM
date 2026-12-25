package io.github.kuucheen.bettergithub.feature.discussions.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.ProgressBar
import io.github.kuucheen.bettergithub.core.designsystem.RadioButton
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.discussions.codeText
import kotlin.math.roundToInt

/** A poll. The results are shown to people who have voted, can't vote, or ask for them. */
@Composable
internal fun PollCard(poll: PollUi, isVoting: Boolean, onVote: (PollOptionUi) -> Unit, modifier: Modifier = Modifier) {
    var showsResults by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<PollOptionUi?>(null) }
    val mayVote = poll.canVote && !poll.hasVoted
    BorderBox(modifier) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Text(codeText(poll.question), style = PrimerTheme.typography.titleSmall)
            if (showsResults || !mayVote) {
                poll.options.forEach { PollResult(it, poll.votes) }
            } else {
                Column {
                    poll.options.forEach { option ->
                        Row(
                            Modifier.fillMaxWidth()
                                .selectable(option == chosen, role = Role.RadioButton) { chosen = option }
                                .heightIn(min = 44.dp),
                            Arrangement.spacedBy(10.dp),
                            Alignment.CenterVertically,
                        ) {
                            RadioButton(option == chosen, null)
                            Text(codeText(option.text), style = PrimerTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (mayVote && !showsResults) Button("Vote", { chosen?.let(onVote) }, enabled = chosen != null, loading = isVoting)
                if (mayVote) {
                    val text = if (showsResults) "Back to voting" else "Show results"
                    Button(text, { showsResults = !showsResults }, variant = ButtonVariant.Invisible)
                }
                Text(
                    if (poll.votes == 1) "1 vote" else "${formatNumber(poll.votes)} votes",
                    style = PrimerTheme.typography.caption,
                    color = PrimerTheme.colors.foreground.muted,
                )
            }
        }
    }
}

@Composable
private fun PollResult(option: PollOptionUi, total: Int) {
    val colors = PrimerTheme.colors
    val share = option.shareOf(total)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (option.isChosen) {
                Octicon(Octicons.CheckCircleFill16, "Your vote", Modifier.padding(top = 2.dp), tint = colors.foreground.accent)
            }
            Text(codeText(option.text), Modifier.weight(1f), style = PrimerTheme.typography.bodyMedium)
            Text("${(share * 100).roundToInt()}%", style = PrimerTheme.typography.bodyMedium, color = colors.foreground.muted)
        }
        ProgressBar(share, Modifier.fillMaxWidth(), color = colors.background.accentEmphasis)
    }
}
