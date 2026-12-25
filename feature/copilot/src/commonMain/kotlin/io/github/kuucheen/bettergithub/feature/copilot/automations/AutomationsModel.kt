package io.github.kuucheen.bettergithub.feature.copilot.automations

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.copilot.shared.Requirement
import io.github.kuucheen.bettergithub.feature.copilot.shared.needing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

@Serializable
private data class AutomationSettings(val canManageAutomations: Boolean = false)

@Serializable
private data class StartedRun(val taskId: String)

/** The automation the user is looking at. [canManage] is false until GitHub confirms it. */
internal data class OpenAutomation(val automation: Automation, val canManage: Boolean = false)

internal class AutomationsModel(private val repo: RepoId?, private val github: GitHubClient) : ScreenModel() {
    private val _open = MutableStateFlow<OpenAutomation?>(null)
    val open: StateFlow<OpenAutomation?> = _open.asStateFlow()

    val automations: Pager<Automation> = pager(Automation::id) { cursor ->
        github.needing(Requirement.ReadAutomations) {
            val page = if (repo == null) {
                getPage<AutomationResponse>("/agents/automations", cursor)
            } else {
                getPage<AutomationResponse>("/agents/repos/$repo/automations", cursor, itemsKey = "automations")
            }
            page.mapNotNull { it.toAutomation(repo) }
        }
    }

    fun open(automation: Automation) {
        _open.value = OpenAutomation(automation)
        action("load:${automation.id}", onError = { if (_open.value?.automation?.id == automation.id) close() }) {
            github.needing(Requirement.ReadAutomations) {
                val details = get<AutomationResponse>(automation.path).toAutomation(automation.repo) ?: automation
                val canManage = get<AutomationSettings>("/agents/repos/${automation.repo}/automations/configuration").canManageAutomations
                // By now the user may have closed it or opened another one.
                _open.update { if (it?.automation?.id == automation.id) OpenAutomation(details, canManage) else it }
            }
        }
    }

    fun close() {
        _open.value = null
    }

    fun setEnabled(automation: Automation, enabled: Boolean) {
        show(automation.copy(isEnabled = enabled))
        action("enable:${automation.id}", onError = { show(automation) }) {
            github.needing(Requirement.ChangeAutomations) { patch<Unit>(automation.path, jsonBody("enabled" to enabled)) }
        }
    }

    fun run(automation: Automation, context: String, onStarted: (Route.AgentTask) -> Unit) = action(RUN) {
        val body = jsonBody("event" to "manual", "context" to context.trim().ifEmpty { null })
        val run = github.needing(Requirement.ChangeAutomations) { post<StartedRun>("${automation.path}/tasks", body) }
        close()
        onStarted(Route.AgentTask(automation.repo, run.taskId))
    }

    fun delete(automation: Automation) = action("delete:${automation.id}") {
        github.needing(Requirement.ChangeAutomations) { delete(automation.path) }
        close()
        automations.update { list -> list.filter { it.id != automation.id } }
    }

    private fun show(automation: Automation) {
        _open.update { if (it?.automation?.id == automation.id) it.copy(automation = automation) else it }
        automations.update { list -> list.map { if (it.id == automation.id) automation else it } }
    }

    private val Automation.path get() = "/agents/repos/$repo/automations/$id"

    companion object {
        const val RUN = "run"
    }
}
