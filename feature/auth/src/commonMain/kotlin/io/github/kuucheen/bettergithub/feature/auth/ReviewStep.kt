package io.github.kuucheen.bettergithub.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.GitHubHost

/** Tells what won't work before the user finds out the hard way. */
@Composable
internal fun ReviewStep(owner: TokenOwner, state: SignInState, model: SignInModel) {
    StepPage("Almost done", onBack = model::back) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(owner.avatarUrl, null, size = 48.dp)
            Column {
                Text(owner.login, style = PrimerTheme.typography.titleMedium)
                Text(state.host.name, color = PrimerTheme.colors.foreground.muted)
            }
        }
        if (state.error != null) Banner(state.error, variant = BannerVariant.Critical)
        if (owner.scopes == null) FineGrainedLimits() else MissingScopes(state.host, owner.scopes)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Button("Continue anyway", model::acceptLimits, Modifier.fillMaxWidth(), ButtonVariant.Primary, ButtonSize.Large, loading = state.busy)
            Button("Use another token", { model.open(SignInStep.Token) }, Modifier.fillMaxWidth(), size = ButtonSize.Large, enabled = !state.busy)
        }
    }
}

@Composable
private fun MissingScopes(host: GitHubHost, granted: Set<String>) {
    Text("The token works, but it lacks some permissions. Without them, these things won't work:")
    BorderBox {
        Column(Modifier.padding(vertical = 6.dp)) {
            host.missingScopes(granted).forEach { scope ->
                ScopeRow(scope) { Octicon(Octicons.X16, null, Modifier.padding(top = 2.dp), tint = PrimerTheme.colors.foreground.danger) }
            }
        }
    }
    Text(
        "You can replace the token later under Settings, Accounts.",
        style = PrimerTheme.typography.bodySmall,
        color = PrimerTheme.colors.foreground.muted,
    )
}

@Composable
private fun FineGrainedLimits() {
    Banner(
        "It works only for the account or organization it was made for. Notifications, packages, your own projects and contributing to " +
            "other people's repositories won't work.\n\nGitHub doesn't reveal which permissions it has, so you may run into more things that are missing.",
        title = "This is a fine-grained token",
        variant = BannerVariant.Warning,
    )
}
