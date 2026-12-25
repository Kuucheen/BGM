package io.github.kuucheen.bettergithub.core.data

import com.russhwolf.settings.ExperimentalSettingsImplementation
import com.russhwolf.settings.KeychainSettings
import io.github.kuucheen.bettergithub.core.network.GitHubException
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.CFBridgingRetain
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrService

/** Keeps values in the Keychain. They never leave this device, and can be read by checks for notifications while it is locked. */
@OptIn(ExperimentalForeignApi::class, ExperimentalSettingsImplementation::class)
internal class KeychainSecureStore : SecureStore {
    private val keychain = KeychainSettings(
        kSecAttrService to CFBridgingRetain("io.github.kuucheen.bettergithub"),
        kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
    )

    /** Null if the Keychain can't be read as well. The user then has to sign in again, but the app must still start. */
    override fun get(key: String): String? = runCatching { keychain.getStringOrNull(key) }.getOrNull()

    override fun put(key: String, value: String) {
        runCatching { keychain.putString(key, value) }.onFailure {
            throw GitHubException.Unexpected("This device couldn't store the token safely. Restart it and try again.")
        }
    }

    override fun remove(key: String) {
        runCatching { keychain.remove(key) }
    }
}
