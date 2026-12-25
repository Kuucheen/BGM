package io.github.kuucheen.bettergithub.feature.actions.api

import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.network.graphql.type.CheckAnnotationLevel
import io.github.kuucheen.bettergithub.feature.actions.graphql.RunAnnotationsQuery
import kotlinx.coroutines.flow.mapNotNull

enum class AnnotationLevel(val singular: String) { Error("error"), Warning("warning"), Notice("notice") }

/** A message that a job left behind. [path] is null when it isn't about a file of the repository. */
data class Annotation(
    val jobId: Long?,
    val jobName: String,
    val level: AnnotationLevel,
    val title: String?,
    val message: String,
    val path: String?,
    val firstLine: Int,
    val lastLine: Int,
)

internal fun RunAnnotationsQuery.Node1.toAnnotations(): List<Annotation> = annotations?.nodes.orEmpty().filterNotNull().map {
    Annotation(
        // The address ends in the ID of the job, which is too large for the number that GraphQL offers.
        jobId = detailsUrl?.substringAfterLast('/')?.toLongOrNull(),
        jobName = name,
        level = when (it.annotationLevel) {
            CheckAnnotationLevel.FAILURE -> AnnotationLevel.Error
            CheckAnnotationLevel.WARNING -> AnnotationLevel.Warning
            else -> AnnotationLevel.Notice
        },
        title = it.title?.ifBlank { null },
        message = it.message.trim(),
        // Messages about the job as a whole are filed under the folder of the workflows.
        path = it.path.takeUnless { path -> path == ".github" || path.isBlank() },
        firstLine = it.location.start.line,
        lastLine = it.location.end.line,
    )
}

/** `1 error and 5 warnings` */
fun List<Annotation>.summary(): String = AnnotationLevel.entries
    .mapNotNull { level -> count { it.level == level }.takeIf { it > 0 }?.let { plural(it, level.singular) } }
    .joinToString(" and ")
