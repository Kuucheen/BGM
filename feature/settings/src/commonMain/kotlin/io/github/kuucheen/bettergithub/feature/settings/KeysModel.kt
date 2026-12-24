package io.github.kuucheen.bettergithub.feature.settings

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** A key as it is listed. [fingerprint] is the key ID for GPG keys. */
internal data class PublicKey(
    val id: Long,
    val kind: KeyKind,
    val title: String,
    val fingerprint: String?,
    val createdAt: Instant?,
    val lastUsed: Instant? = null,
    val expiresAt: Instant? = null,
    val emails: List<String> = emptyList(),
    val readOnly: Boolean = false,
    val revoked: Boolean = false,
)

@Serializable
private data class SshKeyResponse(
    val id: Long,
    val key: String,
    val title: String = "",
    val createdAt: Instant? = null,
    val lastUsed: Instant? = null,
    val readOnly: Boolean = false,
) {
    fun toPublicKey(kind: KeyKind) = PublicKey(id, kind, title, sshFingerprint(key), createdAt, lastUsed, readOnly = readOnly)
}

@Serializable
private data class GpgKeyResponse(
    val id: Long,
    val keyId: String,
    val name: String? = null,
    val emails: List<Email> = emptyList(),
    val createdAt: Instant? = null,
    val expiresAt: Instant? = null,
    val revoked: Boolean = false,
) {
    @Serializable
    data class Email(val email: String? = null)

    fun toPublicKey() = PublicKey(
        id = id,
        kind = KeyKind.Gpg,
        title = name?.ifBlank { null } ?: keyId,
        fingerprint = "Key ID: $keyId",
        createdAt = createdAt,
        expiresAt = expiresAt,
        emails = emails.mapNotNull { it.email },
        revoked = revoked,
    )
}

/** The form for adding a key. */
internal data class KeyDraft(
    val kind: KeyKind,
    val title: String = "",
    val key: String = "",
    val busy: Boolean = false,
    val error: String? = null,
)

internal class KeysModel(private val github: GitHubClient) : ScreenModel() {
    private val loaders: Map<KeyKind, Loader<List<PublicKey>>> = KeyKind.entries.associateWith { kind -> loader { keys(kind) } }

    private val _draft = MutableStateFlow<KeyDraft?>(null)
    val draft: StateFlow<KeyDraft?> = _draft.asStateFlow()

    fun keysOf(kind: KeyKind): Loader<List<PublicKey>> = loaders.getValue(kind)

    fun edit(draft: KeyDraft?) {
        _draft.value = draft
    }

    fun add() {
        val draft = _draft.value?.takeIf { !it.busy } ?: return
        val problem = publicKeyProblem(draft.kind, draft.key)
        if (problem != null) {
            _draft.value = draft.copy(error = problem)
            return
        }
        _draft.value = draft.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                val key = create(draft)
                keysOf(draft.kind).update { it + key }
                _draft.value = null
                showMessage("Key added")
            } catch (e: GitHubException) {
                _draft.update { it?.copy(busy = false, error = e.message) }
            }
        }
    }

    fun delete(key: PublicKey) {
        val loader = keysOf(key.kind)
        val before = loader.state.value.valueOrNull ?: return
        loader.update { it - key }
        action("delete-${key.kind}-${key.id}", onError = { loader.update { before } }) { github.delete("${key.kind.path}/${key.id}") }
    }

    private suspend fun create(draft: KeyDraft): PublicKey {
        val key = draft.key.trim()
        val title = draft.title.trim()
        if (draft.kind == KeyKind.Gpg) {
            return github.post<GpgKeyResponse>(draft.kind.path, jsonBody("name" to title.ifEmpty { null }, "armored_public_key" to key)).toPublicKey()
        }
        val body = jsonBody("title" to title.ifEmpty { sshKeyComment(key) }, "key" to key)
        return github.post<SshKeyResponse>(draft.kind.path, body).toPublicKey(draft.kind)
    }

    private fun keys(kind: KeyKind): Flow<Cached<List<PublicKey>>> = when (kind) {
        KeyKind.Gpg -> github.cachedGet<List<GpgKeyResponse>>(kind.path, "per_page" to 100)
            .map { cached -> Cached(cached.value.map { it.toPublicKey() }, cached.isFresh) }
        else -> github.cachedGet<List<SshKeyResponse>>(kind.path, "per_page" to 100)
            .map { cached -> Cached(cached.value.map { it.toPublicKey(kind) }, cached.isFresh) }
    }
}
