package io.github.kuucheen.bettergithub.feature.auth

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.network.GitHubHost

@Composable
internal fun TokenStep(state: SignInState, model: SignInModel) {
    StepPage("Sign in with a token", onBack = model::back) {
        Section("1. Create a token") {
            CreateToken(state.host)
        }
        Section("2. Paste it here") {
            TokenForm("Sign in", state.busy, state.error, model::signInWithToken)
            Text(
                "The token is stored encrypted on this device and only ever sent to ${state.host.name}.",
                style = PrimerTheme.typography.bodySmall,
                color = PrimerTheme.colors.foreground.muted,
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = PrimerTheme.typography.titleMedium)
        content()
    }
}

/** Leads to the page for creating a token and explains which kind to choose. */
@Composable
internal fun CreateToken(host: GitHubHost) {
    val navigator = LocalNavigator.current
    Text("Everything the app needs is already ticked on the page this opens. Choose how long the token should last, generate it and copy it.")
    Button(
        "Create token on ${host.name}",
        { navigator.openInBrowser(host.newTokenUrl()) },
        Modifier.fillMaxWidth(),
        size = ButtonSize.Large,
        trailingIcon = Octicons.LinkExternal16,
    )
    BorderBox {
        Expandable("What the app needs access to") {
            host.scopes().forEach { ScopeRow(it) }
        }
        Divider()
        Expandable("Classic or fine-grained?") {
            Text(
                "A classic token reaches everything you can access, which is what this app is made for.\n\n" +
                    "A fine-grained token is limited to one account or organization and to the permissions you pick. That is safer, but it " +
                    "never works for notifications, packages, your own projects, or repositories of others that you contribute to.",
                Modifier.padding(horizontal = 16.dp),
                style = PrimerTheme.typography.bodySmall,
                color = PrimerTheme.colors.foreground.muted,
            )
        }
    }
}

@Composable
private fun Expandable(title: String, content: @Composable () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable { expanded = !expanded }.heightIn(min = 48.dp).padding(horizontal = 16.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f))
        Octicon(if (expanded) Octicons.ChevronUp16 else Octicons.ChevronDown16, null, tint = PrimerTheme.colors.foreground.muted)
    }
    if (expanded) Column(Modifier.padding(bottom = 12.dp)) { content() }
}

/** The name of a scope and what it is for. */
@Composable
internal fun ScopeRow(scope: AccessScope, modifier: Modifier = Modifier, leading: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(10.dp)) {
        leading?.invoke()
        Column {
            Text(scope.purpose, style = PrimerTheme.typography.bodySmall)
            Text(scope.name, style = PrimerTheme.typography.codeInline, color = PrimerTheme.colors.foreground.muted)
        }
    }
}
