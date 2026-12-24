package io.github.kuucheen.bettergithub.feature.auth

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TextInput

@Composable
internal fun ServerStep(state: SignInState, model: SignInModel) {
    var address by rememberSaveable { mutableStateOf("") }
    var clientId by rememberSaveable { mutableStateOf("") }
    val submit = { if (address.isNotBlank()) model.useServer(address, clientId) }
    StepPage("Use another server", onBack = model::back) {
        Text(
            "Sign in to GitHub Enterprise Server or to your company's own address on ghe.com.",
            color = PrimerTheme.colors.foreground.muted,
        )
        FormField("Server address", error = state.error) {
            TextInput(
                value = address,
                onValueChange = { address = it },
                placeholder = "github.example.com",
                isError = state.error != null,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
                onSubmit = submit,
            )
        }
        FormField(
            label = "OAuth client ID (optional)",
            hint = "Lets you sign in through the browser, if an administrator has set up an OAuth app with device flow for this server. " +
                "Leave it empty to use a personal access token.",
        ) {
            TextInput(clientId, { clientId = it }, monospace = true, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Go, onSubmit = submit)
        }
        Button("Continue", submit, Modifier.fillMaxWidth(), ButtonVariant.Primary, ButtonSize.Large, enabled = address.isNotBlank(), loading = state.busy)
    }
}
