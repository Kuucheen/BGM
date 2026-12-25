package io.github.kuucheen.bettergithub.feature.pulls.checks

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.CheckAnnotationLevel
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.pulls.graphql.CheckRunDetailsQuery

/** What a check found at one place in the code. */
@Immutable
data class CheckAnnotation(
    val level: CheckAnnotationLevel?,
    val path: String,
    val firstLine: Int,
    val lastLine: Int,
    val title: String?,
    val message: String,
    val details: String?,
)

/** The output of a check run, with its Markdown already rendered. */
@Immutable
data class CheckDetails(
    val title: String?,
    val summaryHtml: String?,
    val textHtml: String?,
    val annotations: List<CheckAnnotation>,
    val annotationCount: Int,
)

class CheckDetailsModel(private val repo: RepoId, private val checkId: String, private val github: GitHubClient) : ScreenModel() {

    val details: Loader<CheckDetails> = freshLoader {
        val run = github.query(CheckRunDetailsQuery(checkId)).node?.onCheckRun ?: throw GitHubException.NotFound()
        CheckDetails(
            title = run.title,
            summaryHtml = run.summary?.render(),
            textHtml = run.text?.render(),
            annotations = run.annotations?.nodes.orEmpty().filterNotNull().map {
                CheckAnnotation(
                    it.annotationLevel,
                    it.path,
                    it.location.start.line,
                    it.location.end.line,
                    it.title,
                    it.message,
                    it.rawDetails,
                )
            },
            annotationCount = run.annotations?.totalCount ?: 0,
        )
    }

    private suspend fun String.render(): String? = if (isBlank()) null else github.renderMarkdown(this, "$repo")
}
