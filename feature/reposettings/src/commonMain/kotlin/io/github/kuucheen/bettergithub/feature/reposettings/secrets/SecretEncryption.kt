package io.github.kuucheen.bettergithub.feature.reposettings.secrets

import com.ionspin.kotlin.crypto.LibsodiumInitializer
import com.ionspin.kotlin.crypto.box.Box
import kotlin.io.encoding.Base64
import kotlinx.serialization.Serializable

/** The key secrets are encrypted with, so that only GitHub can read them. */
@Serializable
class PublicKey(val keyId: String, val key: String)

/** Encrypts [value] as a libsodium sealed box for [publicKey] and returns it in Base64, as GitHub expects it. */
suspend fun encryptSecret(value: String, publicKey: PublicKey): String {
    if (!LibsodiumInitializer.isInitialized()) LibsodiumInitializer.initialize()
    val sealed = Box.seal(value.encodeToByteArray().toUByteArray(), Base64.decode(publicKey.key).toUByteArray())
    return Base64.encode(sealed.toByteArray())
}
