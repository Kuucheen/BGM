package io.github.kuucheen.bettergithub.feature.settings

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.serialization.Serializable

@Serializable
internal data class EmailAddress(
    val email: String,
    val primary: Boolean = false,
    val verified: Boolean = false,
    /** `public`, `private`, or null for addresses other than the primary one. */
    val visibility: String? = null,
)

internal class EmailsModel(private val github: GitHubClient) : ScreenModel() {
    val emails: Loader<List<EmailAddress>> = loader { github.cachedGet<List<EmailAddress>>("/user/emails", "per_page" to 100) }

    /** Calls [onAdded] when GitHub accepted the address, so that it isn't lost otherwise. */
    fun add(address: String, onAdded: () -> Unit) = action(ADD) {
        val added = github.post<List<EmailAddress>>("/user/emails", jsonBody("emails" to listOf(address.trim())))
        emails.update { old -> old + added.filter { new -> old.none { it.email == new.email } } }
        onAdded()
        showMessage("GitHub sent a confirmation link to ${address.trim()}")
    }

    fun delete(address: EmailAddress) {
        emails.update { it - address }
        action("delete:${address.email}", onError = { emails.update { it + address } }) {
            github.delete("/user/emails", jsonBody("emails" to listOf(address.email)))
        }
    }

    fun setPrivate(private: Boolean) {
        // A second change at the same time would be dropped, but still be shown.
        if (VISIBILITY in running.value) return
        val before = emails.state.value.valueOrNull?.firstOrNull { it.primary }?.visibility
        val visibility = if (private) "private" else "public"
        showVisibility(visibility)
        action(VISIBILITY, onError = { showVisibility(before) }) {
            github.patch<Unit>("/user/email/visibility", jsonBody("visibility" to visibility))
        }
    }

    private fun showVisibility(visibility: String?) =
        emails.update { list -> list.map { if (it.primary) it.copy(visibility = visibility) else it } }

    companion object {
        const val ADD = "add"
        private const val VISIBILITY = "visibility"
    }
}

/** Catches typing mistakes. Whether the address exists is up to GitHub's confirmation mail. */
internal fun isEmailAddress(text: String): Boolean = Regex("""[^@\s]+@[^@\s]+\.[^@\s.]+""").matches(text.trim())
