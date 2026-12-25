package io.github.kuucheen.bettergithub.feature.insights.advisories

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.kuucheen.bettergithub.feature.insights.alerts.Cvss
import io.github.kuucheen.bettergithub.feature.insights.alerts.Cwe
import io.github.kuucheen.bettergithub.feature.insights.alerts.Severity
import io.github.kuucheen.bettergithub.feature.insights.shared.Fact
import io.github.kuucheen.bettergithub.feature.insights.shared.FactBox
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator

@Composable
internal fun SeverityLabel(severity: Severity, modifier: Modifier = Modifier) = Label(severity.title, modifier, severity.label)

/** The score of a vulnerability and what it consists of. */
@Composable
internal fun CvssBox(cvss: Cvss, modifier: Modifier = Modifier) {
    val vector = cvss.vectorString ?: return
    val metrics = cvssMetrics(vector).map { Fact(it.name, it.value) }
    val score = cvss.score?.takeIf { it > 0 }?.let { "$it / 10" }
    FactBox(listOfNotNull("CVSS", score).joinToString("  "), metrics + Fact("Vector", vector, monospace = true), modifier)
}

/** The kinds of mistakes that lead to a vulnerability, linked to their descriptions. */
@Composable
internal fun WeaknessBox(weaknesses: List<Cwe>, modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.current
    FactBox(
        if (weaknesses.size == 1) "Weakness" else "Weaknesses",
        weaknesses.map { cwe ->
            Fact(
                cwe.cweId, cwe.name.orEmpty(),
            ) { navigator.openInBrowser("https://cwe.mitre.org/data/definitions/${cwe.cweId.removePrefix("CWE-")}.html") }
        },
        modifier,
    )
}
