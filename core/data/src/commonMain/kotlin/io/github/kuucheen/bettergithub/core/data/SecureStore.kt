package io.github.kuucheen.bettergithub.core.data

/** Stores secrets encrypted: Android Keystore on Android, the Keychain on iOS. */
interface SecureStore {
    fun get(key: String): String?
    fun put(key: String, value: String)
    fun remove(key: String)
}
