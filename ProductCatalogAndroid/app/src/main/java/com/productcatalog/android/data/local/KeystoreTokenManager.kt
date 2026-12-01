package com.productcatalog.android.data.local

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * [TokenManager] backed by the Android Keystore.
 *
 * - An AES-256/GCM key is generated inside the Keystore and never leaves it
 *   (hardware-backed on devices that support it).
 * - Tokens are encrypted with that key; only Base64 `IV + ciphertext` is
 *   written to app-private SharedPreferences.
 * - If decryption fails (e.g. the key was invalidated or data was restored onto
 *   another device), stored tokens are cleared and the user must log in again.
 *
 * Uses only platform APIs, avoiding the deprecated androidx.security-crypto library.
 */
class KeystoreTokenManager(context: Context) : TokenManager {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val lock = Any()

    @Volatile
    private var cachedAccessToken: String? = null

    override fun saveTokens(accessToken: String, refreshToken: String?) {
        require(accessToken.isNotBlank()) { "accessToken must not be blank" }
        synchronized(lock) {
            val editor = prefs.edit().putString(KEY_ACCESS_TOKEN, encrypt(accessToken))
            if (refreshToken.isNullOrBlank()) {
                editor.remove(KEY_REFRESH_TOKEN)
            } else {
                editor.putString(KEY_REFRESH_TOKEN, encrypt(refreshToken))
            }
            check(editor.commit()) { "Failed to persist tokens" }
            cachedAccessToken = accessToken
        }
    }

    override fun getAccessToken(): String? {
        cachedAccessToken?.let { return it }
        synchronized(lock) {
            return readDecrypted(KEY_ACCESS_TOKEN).also { cachedAccessToken = it }
        }
    }

    override fun getRefreshToken(): String? = synchronized(lock) {
        readDecrypted(KEY_REFRESH_TOKEN)
    }

    override fun clearTokens() {
        synchronized(lock) {
            cachedAccessToken = null
            prefs.edit().clear().commit()
        }
    }

    private fun readDecrypted(key: String): String? {
        val stored = prefs.getString(key, null) ?: return null
        return try {
            decrypt(stored)
        } catch (e: GeneralSecurityException) {
            onCorruptStorage(e)
            null
        } catch (e: IllegalArgumentException) {
            onCorruptStorage(e)
            null
        }
    }

    private fun onCorruptStorage(e: Exception) {
        // Log only the failure type, never the stored value.
        Log.w(TAG, "Stored session could not be decrypted (${e.javaClass.simpleName}); clearing it.")
        cachedAccessToken = null
        prefs.edit().clear().commit()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv + cipherText, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        require(bytes.size > GCM_IV_LENGTH) { "Encrypted payload too short" }
        val iv = bytes.copyOfRange(0, GCM_IV_LENGTH)
        val cipherText = bytes.copyOfRange(GCM_IV_LENGTH, bytes.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        return String(cipher.doFinal(cipherText), Charsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .build()

        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            .apply { init(spec) }
            .generateKey()
    }

    private companion object {
        const val TAG = "KeystoreTokenManager"
        const val PREFS_NAME = "secure_session"
        const val KEY_ACCESS_TOKEN = "access_token"
        const val KEY_REFRESH_TOKEN = "refresh_token"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "product_catalog_session_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_SIZE_BITS = 256
        const val GCM_IV_LENGTH = 12
        const val GCM_TAG_LENGTH_BITS = 128
    }
}
