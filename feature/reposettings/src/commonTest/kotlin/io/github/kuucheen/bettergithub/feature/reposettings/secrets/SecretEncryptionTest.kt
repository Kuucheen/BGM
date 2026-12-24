package io.github.kuucheen.bettergithub.feature.reposettings.secrets

import com.ionspin.kotlin.crypto.LibsodiumInitializer
import com.ionspin.kotlin.crypto.box.Box
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalUnsignedTypes::class)
class SecretEncryptionTest {
    @Test
    fun onlyTheOwnerOfTheKeyCanReadTheSecret() = runTest {
        LibsodiumInitializer.initialize()
        val pair = Box.keypair()
        val key = PublicKey("1", Base64.encode(pair.publicKey.toByteArray()))
        val secret = "pässword\nwith a second line 🔑"

        val sealed = Base64.decode(encryptSecret(secret, key)).toUByteArray()

        val opened = Box.sealOpen(sealed, pair.publicKey, pair.secretKey)
        assertEquals(secret, opened.toByteArray().decodeToString())
    }

    @Test
    fun theSameSecretLooksDifferentEveryTime() = runTest {
        LibsodiumInitializer.initialize()
        val key = PublicKey("1", Base64.encode(Box.keypair().publicKey.toByteArray()))
        assertNotEquals(encryptSecret("value", key), encryptSecret("value", key))
    }
}
