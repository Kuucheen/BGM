package io.github.kuucheen.bettergithub.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

/** Lets the back gesture close a page that is part of a screen. */
@Composable
fun OnBack(enabled: Boolean = true, onBack: () -> Unit) {
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = enabled, onBackCompleted = onBack)
}

/** A form that takes the place of the screen it belongs to, for input that is too long for a sheet. */
@Composable
fun FormPage(
    title: String,
    submitText: String,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
    subtitle: String? = null,
    canSubmit: Boolean = true,
    submitting: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    OnBack(onBack = onClose)
    Column(Modifier.fillMaxSize()) {
        TopBar(title, subtitle = subtitle, onBack = onClose, navigationIcon = Octicons.X24) {
            Button(
                submitText,
                onSubmit,
                Modifier.padding(end = 12.dp),
                variant = ButtonVariant.Primary,
                enabled = canSubmit,
                loading = submitting,
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f).imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            content = content,
        )
    }
}
