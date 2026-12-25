package io.github.kuucheen.bettergithub.feature.insights.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonBox
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonText
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException

private const val ATTEMPTS = 12

/**
 * Loads one of the `stats` of a repository. GitHub counts them when somebody asks, and answers without them until it
 * is done, which takes a minute for large repositories.
 */
internal suspend inline fun <reified T> GitHubClient.statistics(repo: RepoId, name: String): T {
    val text = statisticsText(repo, name)
    return withContext(Dispatchers.Default) {
        try {
            GitHubClient.json.decodeFromString(text)
        } catch (_: SerializationException) {
            throw GitHubException.Unexpected("GitHub has no such statistics for this repository.")
        }
    }
}

/** Not cached, since the answer for large repositories has several megabytes. */
internal suspend fun GitHubClient.statisticsText(repo: RepoId, name: String): String {
    repeat(ATTEMPTS) { attempt ->
        val text = getBytes("/repos/$repo/stats/$name", accept = GitHubClient.ACCEPT_JSON).decodeToString().trim()
        // An empty answer means that there are no commits. While GitHub is counting, it sends an object without any fields.
        if (text.isEmpty()) return "[]"
        if (text.startsWith('[') || text.length > 2) return text
        delay(minOf(2 + attempt, 6).seconds)
    }
    throw GitHubException.Unexpected("GitHub is still counting. Please try again in a few minutes.")
}

/** Shown while a chart is loading, with an explanation when that takes long. */
@Composable
internal fun ChartPlaceholder() {
    var isSlow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(4.seconds)
        isSlow = true
    }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
            SkeletonText(width = 120.dp)
            SkeletonBox(Modifier.fillMaxWidth().height(180.dp))
            if (isSlow) {
                Text(
                    "GitHub is counting. This can take a minute the first time.",
                    style = PrimerTheme.typography.bodySmall,
                    color = PrimerTheme.colors.foreground.muted,
                )
            }
        }
        SkeletonList(rows = 5)
    }
}
