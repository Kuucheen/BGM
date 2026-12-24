package io.github.kuucheen.bettergithub.feature.settings

import okio.Buffer
import okio.ByteString.Companion.decodeBase64

internal enum class KeyKind(val title: String, val purpose: String, val path: String) {
    Authentication("Authentication key", "An SSH key for cloning and pushing", "/user/keys"),
    Signing("Signing key", "An SSH key that proves commits and tags are yours", "/user/ssh_signing_keys"),
    Gpg("GPG key", "A GPG key that proves commits and tags are yours", "/user/gpg_keys"),
}

private val SSH_TYPES = setOf(
    "ssh-ed25519",
    "ssh-rsa",
    "ecdsa-sha2-nistp256",
    "ecdsa-sha2-nistp384",
    "ecdsa-sha2-nistp521",
    "sk-ssh-ed25519@openssh.com",
    "sk-ecdsa-sha2-nistp256@openssh.com",
)

private const val GPG_START = "-----BEGIN PGP PUBLIC KEY BLOCK-----"
private const val GPG_END = "-----END PGP PUBLIC KEY BLOCK-----"

/** What is wrong with [text] as a public key, or null if it looks fine. Finds private keys before they leave the device. */
internal fun publicKeyProblem(kind: KeyKind, text: String): String? {
    val key = text.trim()
    return when {
        "PRIVATE KEY" in key -> "This is a private key. Never share it with anyone, not even GitHub. Paste the public key instead."
        kind == KeyKind.Gpg -> gpgProblem(key)
        key.startsWith("-----BEGIN PGP") -> "This is a GPG key. Choose GPG as the type."
        else -> sshProblem(key)
    }
}

private fun gpgProblem(key: String): String? = when {
    !key.startsWith(GPG_START) -> "A GPG public key begins with $GPG_START."
    !key.endsWith(GPG_END) -> "The end of the key is missing. Copy it again, including the last line."
    else -> null
}

private fun sshProblem(key: String): String? {
    val parts = key.split(Regex("\\s+"), limit = 3)
    return when {
        parts[0] == "ssh-dss" -> "GitHub no longer accepts DSA keys. Create an Ed25519 key instead."
        parts[0] !in SSH_TYPES -> "An SSH public key begins with ssh-ed25519, ssh-rsa or ecdsa-sha2-nistp256. It is in the file that ends with .pub."
        '\n' in key -> "Paste a single key without line breaks."
        parts.size < 2 || keyType(parts[1]) != parts[0] -> "The key is damaged or incomplete. Copy the whole line again."
        else -> null
    }
}

/** The data of an SSH key repeats the type in front: its length in four bytes, then the name. */
private fun keyType(base64: String): String? {
    val data = Buffer().write(base64.decodeBase64() ?: return null)
    if (data.size < Int.SIZE_BYTES) return null
    val length = data.readInt()
    return if (length in 1..data.size) data.readUtf8(length.toLong()) else null
}

/** The comment at the end of an SSH key, usually `name@computer`, which makes a good title. */
internal fun sshKeyComment(key: String): String = key.trim().split(Regex("\\s+"), limit = 3).getOrNull(2).orEmpty()

/** The fingerprint `ssh-keygen -l` and github.com show, such as `SHA256:nThbg6k…`. */
internal fun sshFingerprint(key: String): String? =
    key.trim().split(' ').getOrNull(1)?.decodeBase64()?.let { "SHA256:" + it.sha256().base64().trimEnd('=') }
