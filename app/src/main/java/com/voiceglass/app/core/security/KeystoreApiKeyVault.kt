package com.voiceglass.app.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface VaultCipher {
    fun encrypt(plaintext: ByteArray): EncryptedPayload
    fun decrypt(payload: EncryptedPayload): ByteArray
}

data class EncryptedPayload(
    val iv: ByteArray,
    val ciphertext: ByteArray
)

interface KeyValueStorage {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
}

class SharedPrefsKeyValueStorage(context: Context) : KeyValueStorage {
    private val prefs = context.applicationContext.getSharedPreferences(
        "voiceglass_secure_vault",
        Context.MODE_PRIVATE
    )

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String?) {
        prefs.edit().apply {
            if (value == null) remove(key) else putString(key, value)
        }.apply()
    }
}

class AndroidKeystoreVaultCipher(
    private val alias: String = "voiceglass_api_key_aes_gcm"
) : VaultCipher {

    override fun encrypt(plaintext: ByteArray): EncryptedPayload {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(plaintext)
        return EncryptedPayload(iv = cipher.iv, ciphertext = encrypted)
    }

    override fun decrypt(payload: EncryptedPayload): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_BITS, payload.iv)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), spec)
        return cipher.doFinal(payload.ciphertext)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(alias, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}

/**
 * Encrypts and stores the user's Gemini API key using Android Keystore AES-256-GCM.
 * Never logs, hardcodes, or exposes the plaintext key in diagnostics.
 */
class KeystoreApiKeyVault(
    private val storage: KeyValueStorage,
    private val cipher: VaultCipher = AndroidKeystoreVaultCipher()
) {
    constructor(context: Context) : this(
        storage = SharedPrefsKeyValueStorage(context),
        cipher = AndroidKeystoreVaultCipher()
    )

    @Synchronized
    fun saveApiKey(rawKey: String) {
        val cleaned = rawKey.trim()
        if (cleaned.isEmpty()) {
            clearApiKey()
            return
        }
        val encrypted = cipher.encrypt(cleaned.toByteArray(StandardCharsets.UTF_8))
        val encoder = Base64.getEncoder()
        storage.putString(KEY_IV, encoder.encodeToString(encrypted.iv))
        storage.putString(KEY_DATA, encoder.encodeToString(encrypted.ciphertext))
    }

    @Synchronized
    fun getApiKey(): String? {
        val ivEncoded = storage.getString(KEY_IV) ?: return null
        val dataEncoded = storage.getString(KEY_DATA) ?: return null
        return runCatching {
            val decoder = Base64.getDecoder()
            val iv = decoder.decode(ivEncoded)
            val data = decoder.decode(dataEncoded)
            String(cipher.decrypt(EncryptedPayload(iv = iv, ciphertext = data)), StandardCharsets.UTF_8)
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun hasApiKey(): Boolean = !getApiKey().isNullOrBlank()

    fun getMaskedHint(): String {
        val key = getApiKey() ?: return ""
        return if (key.length <= 8) "••••••••" else "${key.take(4)}••••••${key.takeLast(4)}"
    }

    @Synchronized
    fun clearApiKey() {
        storage.putString(KEY_IV, null)
        storage.putString(KEY_DATA, null)
    }

    override fun toString(): String = "KeystoreApiKeyVault(hasKey=${hasApiKey()})"

    companion object {
        private const val KEY_IV = "gemini_key_iv"
        private const val KEY_DATA = "gemini_key_cipher"
    }
}
