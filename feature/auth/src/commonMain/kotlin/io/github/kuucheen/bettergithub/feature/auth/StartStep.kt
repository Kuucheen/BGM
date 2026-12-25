package io.github.kuucheen.bettergithub.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.AppMark
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.AppIcon
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.GitHubHost

@Composable
internal fun StartStep(state: SignInState, model: SignInModel, onBack: (() -> Unit)?) {
    Box(Modifier.fillMaxSize()) {
        BranchArt(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (onBack != null) TopBar("Add account", onBack = onBack)
            Column(
                modifier = Modifier.weight(1f).navigationBarsPadding().widthIn(max = 420.dp).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.weight(1f), Alignment.Center) { Introduction() }
                SignInOptions(state, model)
                Text(
                    "This is an unofficial client. It is not made or endorsed by GitHub.",
                    modifier = Modifier.padding(top = 20.dp),
                    style = PrimerTheme.typography.caption,
                    color = PrimerTheme.colors.foreground.muted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun Introduction() {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        AppMark(AppIcon.Default, size = 88.dp)
        Spacer(Modifier.height(24.dp))
        Text("Better GitHub Mobile", Modifier.semantics { heading() }, style = PrimerTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "Code, issues, pull requests, Actions and everything else from GitHub, made for your phone.",
            modifier = Modifier.widthIn(max = 290.dp),
            style = PrimerTheme.typography.bodyLarge.copy(lineBreak = LineBreak.Heading),
            color = PrimerTheme.colors.foreground.muted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SignInOptions(state: SignInState, model: SignInModel) {
    val wide = Modifier.fillMaxWidth()
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.error != null) Banner(state.error, variant = BannerVariant.Critical)
        if (state.host != GitHubHost.GitHubCom) ChosenServer(state.host, model)
        if (state.clientId.isNotEmpty()) {
            Button("Sign in with GitHub", model::signInWithBrowser, wide, ButtonVariant.Primary, ButtonSize.Large, loading = state.busy)
            Button("Use a personal access token", { model.open(SignInStep.Token) }, wide, size = ButtonSize.Large, enabled = !state.busy)
        } else {
            Button("Sign in with a token", { model.open(SignInStep.Token) }, wide, ButtonVariant.Primary, ButtonSize.Large, Octicons.Key16)
        }
        if (state.host == GitHubHost.GitHubCom) LinkText("Use another server", { model.open(SignInStep.Server) }, Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun ChosenServer(host: GitHubHost, model: SignInModel) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Octicon(Octicons.Server16, null, tint = PrimerTheme.colors.foreground.muted)
        Text(host.name, Modifier.weight(1f), style = PrimerTheme.typography.titleSmall, maxLines = 1)
        IconButton(Octicons.X16, "Use github.com", model::useGitHubCom, iconSize = 16.dp)
    }
}
