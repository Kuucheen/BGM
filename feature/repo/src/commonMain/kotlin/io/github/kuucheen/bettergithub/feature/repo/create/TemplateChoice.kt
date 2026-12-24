package io.github.kuucheen.bettergithub.feature.repo.create

import io.github.kuucheen.bettergithub.core.navigation.RepoId

/** Hands a template from "Use this template" to the form for new repositories, whose route has no room for it. */
class TemplateChoice {
    private var offered: RepoId? = null

    fun offer(template: RepoId) {
        offered = template
    }

    /** The offered template. It is only returned once, so that the next new repository starts empty. */
    fun take(): RepoId? = offered.also { offered = null }
}
