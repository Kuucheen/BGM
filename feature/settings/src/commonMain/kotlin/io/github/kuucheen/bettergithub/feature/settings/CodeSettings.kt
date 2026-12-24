package io.github.kuucheen.bettergithub.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.code.CodeView
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.data.Preference
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

private val FONT_SIZES = 8..22

private val SAMPLE = """
    /** Greets everyone who opened a pull request. */
    fun greet(people: List<Person>): String {
        val names = people.filter { it.isContributor }.joinToString(", ") { it.name }
        return if (names.isEmpty()) "Nobody yet" else "Thank you, ${'$'}names!"
    }
""".trimIndent()

@Composable
internal fun CodeSettingsSheet(settings: AppSettings, onDismiss: () -> Unit) {
    BottomSheet(onDismiss, title = "Code") {
        BorderBox(Modifier.padding(16.dp)) {
            CodeView(SAMPLE, "Greeting.kt", Modifier.fillMaxWidth().height(170.dp))
        }
        FontSizeRow(settings.codeFontSize)
        PreferenceSwitch(settings.codeWrapLines, "Wrap long lines")
        PreferenceSwitch(settings.codeShowLineNumbers, "Show line numbers")
        PreferenceSwitch(settings.diffIgnoreWhitespace, "Hide whitespace changes", "Leaves out lines of a diff where only spaces changed.")
        Box(Modifier.height(16.dp))
    }
}

@Composable
private fun FontSizeRow(preference: Preference<Int>) {
    val size by preference.flow.collectAsStateWithLifecycle()
    ActionListItem(
        text = "Font size",
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(Octicons.Dash16, "Smaller", { preference.value = size - 1 }, enabled = size > FONT_SIZES.first, iconSize = 16.dp)
                Text("$size", Modifier.widthIn(min = 24.dp), textAlign = TextAlign.Center)
                IconButton(Octicons.Plus16, "Larger", { preference.value = size + 1 }, enabled = size < FONT_SIZES.last, iconSize = 16.dp)
            }
        },
    )
}

@Composable
internal fun PreferenceSwitch(preference: Preference<Boolean>, text: String, description: String? = null) {
    val checked by preference.flow.collectAsStateWithLifecycle()
    SwitchRow(text, checked, { preference.value = it }, description = description)
}
