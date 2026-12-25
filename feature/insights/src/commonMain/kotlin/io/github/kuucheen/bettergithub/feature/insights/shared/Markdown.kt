package io.github.kuucheen.bettergithub.feature.insights.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonText
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Turns texts from the REST API, which only has their Markdown, into HTML. */
internal class MarkdownModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    private val texts = mutableMapOf<String, Loader<String>>()

    fun html(markdown: String): Loader<String> = texts.getOrPut(markdown) { freshLoader { github.renderMarkdown(markdown, "$repo") } }
}

/** Shows [text] as it was written if it can't be rendered. */
@Composable
internal fun Markdown(text: String, repo: RepoId, modifier: Modifier = Modifier) {
    val model = koinViewModel<MarkdownModel>(key = "markdown:$repo") { parametersOf(repo) }
    val state by model.html(text).state.collectAsStateWithLifecycle()
    when (val current = state) {
        LoadState.Loading -> Column(modifier, Arrangement.spacedBy(10.dp)) {
            SkeletonText(width = 280.dp)
            SkeletonText(width = 240.dp)
            SkeletonText(width = 260.dp)
        }
        is LoadState.Failed -> Text(text, modifier)
        is LoadState.Loaded -> GitHubHtml(current.value, modifier, repo)
    }
}
