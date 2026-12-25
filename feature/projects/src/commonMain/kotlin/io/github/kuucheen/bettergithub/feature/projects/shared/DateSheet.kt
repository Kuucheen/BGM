package io.github.kuucheen.bettergithub.feature.projects.shared

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.ui.CalendarMonth
import kotlinx.datetime.LocalDate

/** Asks for a day. [onSelect] gets null when the user clears the date. */
@Composable
internal fun DateSheet(title: String, selected: LocalDate?, onSelect: (LocalDate?) -> Unit, onDismiss: () -> Unit) {
    BottomSheet(onDismiss, title) {
        CalendarMonth(selected, {
            onSelect(it)
            onDismiss()
        }, Modifier.padding(16.dp))
        if (selected != null) {
            Button(
                "Clear date",
                {
                    onSelect(null)
                    onDismiss()
                },
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            )
        }
    }
}
