package io.github.kuucheen.bettergithub.feature.insights.alerts

import androidx.compose.runtime.Composable
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubException

/** Why there are no alerts to see. */
internal enum class Unavailable { TurnedOff, NoAnalysis, NoAccess }

private val OFF = listOf("disabled", "not enabled", "must be enabled", "archived")

/** GitHub answers with "403" or "404" in all of these cases and explains the reason only in the text. */
internal fun GitHubException.unavailable(): Unavailable? {
    if (this !is GitHubException.Forbidden && this !is GitHubException.NotFound) return null
    // A missing scope of the token has an explanation and a remedy of its own.
    if (this is GitHubException.Forbidden && missingScopes.isNotEmpty()) return null
    return when {
        "no analysis found" in message.lowercase() -> Unavailable.NoAnalysis
        OFF.any { it in message.lowercase() } -> Unavailable.TurnedOff
        else -> Unavailable.NoAccess
    }
}

@Composable
internal fun UnavailableAlerts(repo: RepoId, kind: AlertKind, reason: Unavailable, canAdminister: Boolean) {
    val navigator = LocalNavigator.current
    val settings: (@Composable () -> Unit)? = if (canAdminister) {
        { Button("Open settings", { navigator.navigate(Route.RepoSettings(repo, "security_analysis")) }) }
    } else {
        null
    }
    when (reason) {
        Unavailable.TurnedOff -> Blankslate(
            "${kind.title} ${if (kind == AlertKind.Dependabot) "are" else "is"} turned off",
            description = kind.purpose,
            icon = Octicons.ShieldSlash24,
            action = settings,
        )
        Unavailable.NoAnalysis -> Blankslate(
            "No analysis yet",
            description = "Code scanning is on, but nothing has been analyzed so far.",
            icon = Octicons.Codescan24,
            action = settings,
        )
        Unavailable.NoAccess -> Blankslate(
            "You can't see these alerts",
            description = "GitHub only shows them to people who maintain $repo or were given access to its security alerts.",
            icon = Octicons.Lock24,
        )
    }
}

internal val AlertKind.purpose: String
    get() = when (this) {
        AlertKind.Dependabot -> "Dependabot tells you when a dependency has a known vulnerability."
        AlertKind.CodeScanning -> "Code scanning finds vulnerabilities and mistakes in your code."
        AlertKind.SecretScanning -> "Secret scanning finds passwords, tokens and keys that were committed by accident."
    }
