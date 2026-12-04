package com.madhumangal.core.security

import android.content.Context
import android.util.Base64
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.AeadKeyTemplates
import com.madhumangal.core.pluginapi.security.SecretAliases
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class TinkCredentialVaultTest {

    private lateinit var context: Context
    private lateinit var aead: Aead
    private lateinit var vault: TinkCredentialVault

    @Before
    fun setUp() {
        AeadConfig.register()
        context = RuntimeEnvironment.getApplication()
        val keysetHandle = KeysetHandle.generateNew(AeadKeyTemplates.AES256_GCM)
        aead = keysetHandle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
        vault = TinkCredentialVault.createWithAeadForTest(context, aead)
    }

    @Test
    fun putGetHasDeleteRoundtripEncryptsSecretsWithAadAndBase64() = runTest {
        val geminiSecret = "AIzaSyTestSecretKey_987654321"
        val hfSecret = "hf_testTokenValue_123456"

        assertFalse(vault.hasSecret(SecretAliases.CLOUD_GEMINI_API_KEY))
        assertFalse(vault.hasSecret(SecretAliases.HUGGING_FACE_TOKEN))
        assertNull(vault.getSecret(SecretAliases.CLOUD_GEMINI_API_KEY).getOrThrow())

        assertTrue(vault.putSecret(SecretAliases.CLOUD_GEMINI_API_KEY, geminiSecret).isSuccess)
        assertTrue(vault.putSecret(SecretAliases.HUGGING_FACE_TOKEN, hfSecret).isSuccess)

        assertTrue(vault.hasSecret(SecretAliases.CLOUD_GEMINI_API_KEY))
        assertTrue(vault.hasSecret(SecretAliases.HUGGING_FACE_TOKEN))

        assertEquals(geminiSecret, vault.getSecret(SecretAliases.CLOUD_GEMINI_API_KEY).getOrThrow())
        assertEquals(hfSecret, vault.getSecret(SecretAliases.HUGGING_FACE_TOKEN).getOrThrow())

        // Verify raw SharedPreferences never stores plaintext and uses Base64-encoded Tink ciphertext
        val rawPrefs = context.getSharedPreferences("madhumangal_encrypted_vault", Context.MODE_PRIVATE)
        val storedGemini = rawPrefs.getString(SecretAliases.CLOUD_GEMINI_API_KEY, null)
        val storedHf = rawPrefs.getString(SecretAliases.HUGGING_FACE_TOKEN, null)

        assertNotNull(storedGemini)
        assertNotNull(storedHf)
        assertNotEquals(geminiSecret, storedGemini)
        assertNotEquals(hfSecret, storedHf)
        assertFalse(storedGemini!!.contains(geminiSecret))
        assertFalse(storedHf!!.contains(hfSecret))

        val decodedGeminiCipher = Base64.decode(storedGemini, Base64.NO_WRAP)
        val decodedHfCipher = Base64.decode(storedHf, Base64.NO_WRAP)
        assertTrue(decodedGeminiCipher.size > geminiSecret.toByteArray().size)
        assertTrue(decodedHfCipher.size > hfSecret.toByteArray().size)

        val decryptedDirect = String(
            aead.decrypt(decodedGeminiCipher, SecretAliases.CLOUD_GEMINI_API_KEY.toByteArray(Charsets.UTF_8)),
            Charsets.UTF_8
        )
        assertEquals(geminiSecret, decryptedDirect)

        // Delete secret removes entry cleanly
        assertTrue(vault.deleteSecret(SecretAliases.CLOUD_GEMINI_API_KEY).isSuccess)
        assertFalse(vault.hasSecret(SecretAliases.CLOUD_GEMINI_API_KEY))
        assertNull(vault.getSecret(SecretAliases.CLOUD_GEMINI_API_KEY).getOrThrow())

        // Hugging Face token remains intact
        assertTrue(vault.hasSecret(SecretAliases.HUGGING_FACE_TOKEN))
        assertEquals(hfSecret, vault.getSecret(SecretAliases.HUGGING_FACE_TOKEN).getOrThrow())

        // Putting empty string removes secret
        assertTrue(vault.putSecret(SecretAliases.HUGGING_FACE_TOKEN, "").isSuccess)
        assertFalse(vault.hasSecret(SecretAliases.HUGGING_FACE_TOKEN))
    }
}
