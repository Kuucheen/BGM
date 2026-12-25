package io.github.kuucheen.bettergithub.core.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import io.github.kuucheen.bettergithub.core.network.GitHubException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts values with an AES key that never leaves the Android Keystore. */
internal class KeystoreSecureStore(context: Context) : SecureStore {
    // Excluded from backups (see backup_rules.xml), since the key can't be restored on another device.
    private val preferences = context.getSharedPreferences("secrets", Context.MODE_PRIVATE)

    override fun get(key: String): String? {
        val stored = preferences.getString(key, null) ?: return null
        return try {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, bytes, 0, IV_LENGTH))
            cipher.doFinal(bytes, IV_LENGTH, bytes.size - IV_LENGTH).decodeToString()
        } catch (_: Exception) {
            // The key is gone, for example after a restore, or the Keystore is broken, which it reports with exceptions of
            // all kinds. The user has to sign in again, but the app must still start.
            null
        }
    }

    override fun put(key: String, value: String) {
        val encrypted = try {
            encrypt(value)
        } catch (_: Exception) {
            // Keys can become unusable, for example through system updates. Nothing is lost with it that could still be read.
            try {
                KeyStore.getInstance(PROVIDER).apply { load(null) }.deleteEntry(ALIAS)
                encrypt(value)
            } catch (_: Exception) {
                throw GitHubException.Unexpected("This device couldn't store the token safely. Restart it and try again.")
            }
        }
        preferences.edit { putString(key, encrypted) }
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val bytes = cipher.iv + cipher.doFinal(value.encodeToByteArray())
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    override fun remove(key: String) = preferences.edit { remove(key) }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "secrets"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
    }
}
