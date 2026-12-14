package com.example.core

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedPayload(
    val ciphertextBase64: String,
    val ivBase64: String
)

/**
 * AES-256-GCM message encryption engine for NEGM CONNECT Messenger.
 * Derives a deterministic 256-bit room session key from the shared conversation ID
 * and authenticated participant set, encrypting each message with a unique 96-bit random IV.
 */
object NegmCryptoEngine {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12
    private val secureRandom = SecureRandom()

    fun deriveConversationKey(chatId: String, memberUids: List<String>): ByteArray {
        val canonical = buildString {
            append("negm-connect-v1:")
            append(chatId.trim())
            append(':')
            append(memberUids.map { it.trim() }.sorted().joinToString(","))
        }
        return MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
    }

    fun encrypt(plaintext: String, chatId: String, memberUids: List<String>): EncryptedPayload {
        val keyBytes = deriveConversationKey(chatId, memberUids)
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return EncryptedPayload(
            ciphertextBase64 = Base64.encodeToString(encrypted, Base64.NO_WRAP),
            ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        )
    }

    fun decrypt(ciphertextBase64: String, ivBase64: String, chatId: String, memberUids: List<String>): String {
        return try {
            val keyBytes = deriveConversationKey(chatId, memberUids)
            val iv = Base64.decode(ivBase64, Base64.DEFAULT)
            val cipherBytes = Base64.decode(ciphertextBase64, Base64.DEFAULT)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            // If payload was stored prior to key rotation or malformed, return safe indicator
            "[Encrypted payload]"
        }
    }
}
