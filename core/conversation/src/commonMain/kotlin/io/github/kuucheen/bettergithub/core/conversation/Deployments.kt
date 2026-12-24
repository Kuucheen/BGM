package io.github.kuucheen.bettergithub.core.conversation

import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.graphql.type.DeploymentStatusState

/** Describes a deployment by its latest status, with a link to the deployed page if there is one. */
internal fun EventSource.deployment(state: DeploymentStatusState?, environment: String?, url: String?): TimelineEntry {
    val failed = state == DeploymentStatusState.FAILURE || state == DeploymentStatusState.ERROR
    return entry(Octicons.Rocket16, if (failed) EventTone.Closed else EventTone.Default) {
        text(
            when (state) {
                DeploymentStatusState.SUCCESS -> "deployed to "
                DeploymentStatusState.FAILURE, DeploymentStatusState.ERROR -> "had a problem deploying to "
                DeploymentStatusState.IN_PROGRESS -> "started deploying to "
                DeploymentStatusState.QUEUED, DeploymentStatusState.PENDING, DeploymentStatusState.WAITING -> "requested a deployment to "
                else -> "temporarily deployed to "
            },
        )
        if (url.isNullOrBlank()) strong(environment ?: "an environment") else link(environment ?: "an environment", url)
    }
}
