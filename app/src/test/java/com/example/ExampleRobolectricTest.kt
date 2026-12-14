package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.FirebaseSafe
import com.example.core.NegmCryptoEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("NEGM CONNECT", appName)
    }

    @Test
    fun `crypto engine encrypts and decrypts message symmetrically`() {
        val chatId = "chat_demo_01"
        val members = listOf("uid_alice", "uid_bob")
        val plaintext = "مرحبا NEGM CONNECT - End-to-End Encrypted"
        val encrypted = NegmCryptoEngine.encrypt(plaintext, chatId, members)
        assertNotEquals(plaintext, encrypted.ciphertextBase64)
        assertTrue(encrypted.ivBase64.isNotBlank())

        // Order of memberUids should normalize deterministically
        val decrypted = NegmCryptoEngine.decrypt(
            ciphertextBase64 = encrypted.ciphertextBase64,
            ivBase64 = encrypted.ivBase64,
            chatId = chatId,
            memberUids = listOf("uid_bob", "uid_alice")
        )
        assertEquals(plaintext, decrypted)

        // Wrong chatId must fail cleanly without leaking plaintext
        val tampered = NegmCryptoEngine.decrypt(
            ciphertextBase64 = encrypted.ciphertextBase64,
            ivBase64 = encrypted.ivBase64,
            chatId = "wrong_chat",
            memberUids = members
        )
        assertEquals("[Encrypted payload]", tampered)
    }

    @Test
    fun `firebase safe helpers do not crash without static R string refs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Just verify safe resource lookups never throw even if keys vary
        FirebaseSafe.getWebClientId(context)
        FirebaseSafe.getFirestoreDatabaseId(context)
        assertTrue(true)
    }
}
