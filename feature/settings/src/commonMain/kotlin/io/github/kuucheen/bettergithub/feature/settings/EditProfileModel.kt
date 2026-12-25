package io.github.kuucheen.bettergithub.feature.settings

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

@Serializable
internal data class Profile(
    val login: String,
    val avatarUrl: String,
    val name: String? = null,
    val bio: String? = null,
    val company: String? = null,
    val location: String? = null,
    val blog: String? = null,
    val twitterUsername: String? = null,
    val hireable: Boolean? = null,
)

/** What the user typed. Empty texts remove the value from the profile. */
internal data class ProfileForm(
    val name: String = "",
    val bio: String = "",
    val company: String = "",
    val location: String = "",
    val website: String = "",
    val twitter: String = "",
    val hireable: Boolean = false,
) {
    val bioTooLong: Boolean get() = bio.length > MAX_BIO_LENGTH

    /** The request body with everything that differs from [original]. */
    fun changesFrom(original: ProfileForm): JsonObject = JsonObject(
        buildMap {
            fun text(field: String, value: String, old: String) {
                if (value.trim() != old.trim()) put(field, JsonPrimitive(value.trim()))
            }
            text("name", name, original.name)
            text("bio", bio, original.bio)
            text("company", company, original.company)
            text("location", location, original.location)
            text("blog", website, original.website)
            val handle = twitterHandle(twitter)
            if (handle != twitterHandle(original.twitter)) put("twitter_username", if (handle.isEmpty()) JsonNull else JsonPrimitive(handle))
            if (hireable != original.hireable) put("hireable", JsonPrimitive(hireable))
        },
    )

    companion object {
        const val MAX_BIO_LENGTH = 160
    }
}

internal fun Profile.toForm() = ProfileForm(
    name = name.orEmpty(),
    bio = bio.orEmpty(),
    company = company.orEmpty(),
    location = location.orEmpty(),
    website = blog.orEmpty(),
    twitter = twitterUsername.orEmpty(),
    hireable = hireable == true,
)

/** GitHub wants the bare name, but people also type `@name` or paste the address of their profile. */
internal fun twitterHandle(text: String): String =
    text.trim().substringBefore('?').trimEnd('/').substringAfterLast('/').removePrefix("@")

internal class EditProfileModel(private val github: GitHubClient) : ScreenModel() {
    private val _form = MutableStateFlow(ProfileForm())
    val form: StateFlow<ProfileForm> = _form.asStateFlow()

    /** The profile the form was last compared with. */
    private var shown: Profile? = null

    /** Not taken from the cache, so that nobody edits an outdated profile. */
    val profile: Loader<Profile> = freshLoader {
        github.get<Profile>("/user").also { loaded ->
            // Refreshing must not throw away what the user has typed.
            val isEdited = shown != null && _form.value != shown?.toForm()
            if (!isEdited) _form.value = loaded.toForm()
            shown = loaded
        }
    }

    fun edit(form: ProfileForm) {
        _form.value = form
    }

    fun save(original: Profile) = action {
        val saved = github.patch<Profile>("/user", _form.value.changesFrom(original.toForm()))
        shown = saved
        profile.update { saved }
        _form.value = saved.toForm()
        showMessage("Profile updated")
    }
}
