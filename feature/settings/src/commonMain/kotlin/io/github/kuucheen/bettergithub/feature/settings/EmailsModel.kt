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

    fun add(address: String) = action {
        val added = github.post<List<EmailAddress>>("/user/emails", jsonBody("emails" to listOf(address.trim())))
        emails.update { old -> old + added.filter { new -> old.none { it.email == new.email } } }
        showMessage("GitHub sent a confirmation link to ${address.trim()}")
    }

    fun delete(address: EmailAddress) {
        val before = emails.state.value.valueOrNull ?: return
        emails.update { it - address }
        action(onError = { emails.update { before } }) {
            github.delete("/user/emails", jsonBody("emails" to listOf(address.email)))
        }
    }

    fun setPrivate(private: Boolean) {
        val before = emails.state.value.valueOrNull ?: return
        val visibility = if (private) "private" else "public"
        emails.update { list -> list.map { if (it.primary) it.copy(visibility = visibility) else it } }
        action(onError = { emails.update { before } }) {
            github.patch<Unit>("/user/email/visibility", jsonBody("visibility" to visibility))
        }
    }
}

/** Catches typing mistakes. Whether the address exists is up to GitHub's confirmation mail. */
internal fun isEmailAddress(text: String): Boolean = Regex("""[^@\s]+@[^@\s]+\.[^@\s.]+""").matches(text.trim())
