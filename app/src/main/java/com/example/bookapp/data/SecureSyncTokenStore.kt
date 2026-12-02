package com.example.bookapp.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Stores the Sync bearer token encrypted with an Android Keystore AES-GCM key. */
internal object SecureSyncTokenStore {
    private const val PREFS = "tazieh_sync"
    private const val LEGACY_KEY = "server_token"
    private const val CIPHER_KEY = "server_token_ciphertext"
    private const val IV_KEY = "server_token_iv"
    private const val ALIAS = "tazieh.sync.token.v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    @Synchronized fun get(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ciphertext = prefs.getString(CIPHER_KEY, null)
        val iv = prefs.getString(IV_KEY, null)
        if (!ciphertext.isNullOrBlank() && !iv.isNullOrBlank()) {
            return runCatching {
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
                String(cipher.doFinal(Base64.decode(ciphertext, Base64.NO_WRAP)), Charsets.UTF_8)
            }.getOrDefault("")
        }
        // One-time migration from the previous plaintext preference.
        val legacy = prefs.getString(LEGACY_KEY, null)?.trim().orEmpty()
        if (legacy.isEmpty()) return ""
        val migrated = runCatching { set(context, legacy) }.isSuccess
        if (migrated) return legacy
        // Fail closed: never keep using a plaintext token if Keystore migration fails.
        prefs.edit().remove(LEGACY_KEY).apply()
        return ""
    }

    @Synchronized fun set(context: Context, value: String) {
        val clean = value.trim()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (clean.isEmpty()) {
            prefs.edit().remove(CIPHER_KEY).remove(IV_KEY).remove(LEGACY_KEY).apply()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(clean.toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString(CIPHER_KEY, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(IV_KEY, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .remove(LEGACY_KEY)
            .apply()
        encrypted.fill(0)
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
