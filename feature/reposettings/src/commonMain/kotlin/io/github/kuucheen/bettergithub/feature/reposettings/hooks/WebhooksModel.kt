package io.github.kuucheen.bettergithub.feature.reposettings.hooks

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.feature.reposettings.Form
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsModel
import kotlinx.coroutines.delay

class WebhooksModel(repo: RepoId, private val github: GitHubClient) : SettingsModel() {
    private val path = "/repos/$repo/hooks"

    val hooks: Loader<List<Webhook>> = freshLoader { github.getPage<Webhook>(path, null, perPage = 100).items }

    fun delete(hook: Webhook) {
        val before = hooks.state.value.valueOrNull ?: return
        hooks.change("delete:${hook.id}", before, before - hook, { it }) { github.delete("$path/${hook.id}") }
    }

    fun ping(hook: Webhook) {
        action("ping:${hook.id}") {
            github.post<Unit>("$path/${hook.id}/pings")
            showMessage("Ping sent. The recent deliveries show the answer.")
        }
    }
}

/** Creates a webhook if [id] is null, or changes that one. */
class WebhookModel(repo: RepoId, private val id: Long?, private val github: GitHubClient) : SettingsModel() {
    private val path = "/repos/$repo/hooks"

    val form: Loader<Form<WebhookDraft>> = freshLoader {
        val draft = if (id == null) WebhookDraft() else github.get<Webhook>("$path/$id").toDraft()
        Form(draft, draft)
    }

    fun edit(change: WebhookDraft.() -> WebhookDraft) = form.update { it.copy(draft = it.draft.change()) }

    fun save(form: Form<WebhookDraft>) {
        action(SAVE) {
            if (id == null) {
                github.post<Unit>(path, form.draft.toCreateBody())
            } else {
                val config = form.draft.configSince(form.original)
                if (config.isNotEmpty()) github.patch<Unit>("$path/$id/config", config)
                form.draft.hookSince(form.original)?.let { github.patch<Unit>("$path/$id", it) }
            }
            close()
        }
    }

    fun delete() {
        action(DELETE) {
            github.delete("$path/${id ?: return@action}")
            close()
        }
    }

    companion object {
        const val SAVE = "save"
        const val DELETE = "delete"
    }
}

class DeliveriesModel(repo: RepoId, hookId: Long, github: GitHubClient) : SettingsModel() {
    val deliveries: Pager<Delivery> = pager(Delivery::id) { github.getPage("/repos/$repo/hooks/$hookId/deliveries", it) }
}

class DeliveryModel(repo: RepoId, hookId: Long, id: Long, private val github: GitHubClient) : SettingsModel() {
    private val path = "/repos/$repo/hooks/$hookId/deliveries/$id"

    val delivery: Loader<DeliveryDetails> = freshLoader { github.get(path) }

    fun redeliver() {
        action(REDELIVER) {
            github.post<Unit>("$path/attempts")
            // The new attempt only shows up in the list after it was made.
            delay(1_500)
            showMessage("Sent again. The result is at the top of the recent deliveries.")
            close()
        }
    }

    companion object {
        const val REDELIVER = "redeliver"
    }
}
