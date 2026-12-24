package io.github.kuucheen.bettergithub.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

/** A masked input for a token and the button that submits it. */
@Composable
internal fun TokenForm(submitText: String, busy: Boolean, error: String?, onSubmit: (token: String) -> Unit) {
    // Deliberately not saveable: saved state ends up on disk in plain text.
    var token by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val submit = { if (token.isNotBlank()) onSubmit(token) }
    FormField("Token", error = error) {
        TextInput(
            value = token,
            onValueChange = { token = it },
            placeholder = "ghp_…",
            leadingIcon = Octicons.Key16,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (token.isNotEmpty()) {
                        IconButton(
                            if (visible) Octicons.EyeClosed16 else Octicons.Eye16,
                            if (visible) "Hide token" else "Show token",
                            { visible = !visible },
                            Modifier.size(40.dp),
                            iconSize = 16.dp,
                        )
                    }
                    IconButton(
                        Octicons.Paste16,
                        "Paste token",
                        { clipboard.getText()?.let { token = it.text.trim() } },
                        Modifier.size(40.dp),
                        iconSize = 16.dp,
                    )
                }
            },
            isError = error != null,
            monospace = visible,
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Go,
            onSubmit = submit,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        )
    }
    Button(submitText, submit, Modifier.fillMaxWidth(), ButtonVariant.Primary, ButtonSize.Large, enabled = token.isNotBlank(), loading = busy)
}
