package io.github.kuucheen.bettergithub.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.LocalToaster
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator

@Composable
internal fun DeviceStep(step: SignInStep.Device, state: SignInState, model: SignInModel) {
    StepPage("Sign in with GitHub", onBack = model::back) {
        if (step.failure == null) {
            EnterCode(step.code, confirmed = state.busy)
        } else {
            Banner(step.failure, variant = BannerVariant.Critical, title = "You're not signed in yet")
            Button("Get a new code", model::signInWithBrowser, Modifier.fillMaxWidth(), ButtonVariant.Primary, ButtonSize.Large, loading = state.busy)
            Button("Use a personal access token", { model.open(SignInStep.Token) }, Modifier.fillMaxWidth(), size = ButtonSize.Large)
        }
    }
}

@Composable
private fun EnterCode(code: DeviceCode, confirmed: Boolean) {
    val navigator = LocalNavigator.current
    val clipboard = LocalClipboardManager.current
    val toaster = LocalToaster.current
    val muted = PrimerTheme.colors.foreground.muted
    val page = code.verificationUri.substringAfter("://")
    Text("Enter this code on $page and allow the app to use your account.")
    BorderBox {
        Row(Modifier.fillMaxWidth().padding(start = 60.dp, top = 20.dp, end = 12.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            SelectionContainer(Modifier.weight(1f)) {
                Text(
                    code.userCode,
                    Modifier.fillMaxWidth(),
                    style = PrimerTheme.typography.codeBlock.copy(fontSize = 30.sp, lineHeight = 40.sp, letterSpacing = 2.sp),
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
            IconButton(
                Octicons.Copy16,
                "Copy code",
                onClick = {
                    clipboard.setText(AnnotatedString(code.userCode))
                    toaster.show("Code copied")
                },
                iconSize = 16.dp,
            )
        }
    }
    Button(
        "Copy code and open GitHub",
        onClick = {
            clipboard.setText(AnnotatedString(code.userCode))
            navigator.openInBrowser(code.verificationUri)
        },
        modifier = Modifier.fillMaxWidth(),
        variant = ButtonVariant.Primary,
        size = ButtonSize.Large,
        trailingIcon = Octicons.LinkExternal16,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Spinner(size = 16.dp)
        Text(if (confirmed) "Confirmed. Signing you in…" else "Waiting for you to confirm in the browser…", color = muted)
    }
    Text(
        "The code is valid for ${code.expiresIn / 60} minutes. Never enter a code that someone else sent you.",
        style = PrimerTheme.typography.bodySmall,
        color = muted,
    )
}
