package com.voiceglass.app.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class KeystoreApiKeyVaultTest {

    private class InMemoryStorage : KeyValueStorage {
        private val map = mutableMapOf<String, String>()
        override fun getString(key: String): String? = map[key]
        override fun putString(key: String, value: String?) {
            if (value == null) map.remove(key) else map[key] = value
        }
    }

    private class InMemoryAesGcmCipher : VaultCipher {
        private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

        override fun encrypt(plaintext: ByteArray): EncryptedPayload {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, key)
            return EncryptedPayload(iv = c.iv, ciphertext = c.doFinal(plaintext))
        }

        override fun decrypt(payload: EncryptedPayload): ByteArray {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, payload.iv))
            return c.doFinal(payload.ciphertext)
        }
    }

    @Test
    fun saveGetMaskClear_neverLeaksPlaintextInToString() {
        val storage = InMemoryStorage()
        val vault = KeystoreApiKeyVault(storage, InMemoryAesGcmCipher())

        assertFalse(vault.hasApiKey())
        assertNull(vault.getApiKey())

        val secret = "AIzaSyTestSecretKey123456"
        vault.saveApiKey("  $secret  ")

        assertTrue(vault.hasApiKey())
        assertEquals(secret, vault.getApiKey())
        assertEquals("AIza••••••3456", vault.getMaskedHint())
        assertFalse(vault.toString().contains(secret))

        vault.clearApiKey()
        assertFalse(vault.hasApiKey())
        assertNull(vault.getApiKey())
    }
}
