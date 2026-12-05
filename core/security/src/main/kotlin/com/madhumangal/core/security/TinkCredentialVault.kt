package com.madhumangal.core.security

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.aead.AeadKeyTemplates
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.madhumangal.core.pluginapi.security.CredentialVault
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android Keystore + Google Tink AEAD (AES-256-GCM) implementation of CredentialVault.
 * Secrets are encrypted per alias with AAD binding so ciphertexts cannot be transplanted.
 */
@Singleton
class TinkCredentialVault private constructor(
    private val context: Context,
    private val aeadFactory: () -> Aead
) : CredentialVault {

    @Inject
    constructor(@ApplicationContext context: Context) : this(
        context = context,
        aeadFactory = { buildAndroidKeystoreAead(context) }
    )

    private val mutex = Mutex()

    @Volatile
    private var cachedAead: Aead? = null

    private val prefs: SharedPreferences by lazy {
        context.applicationContext.getSharedPreferences(VAULT_PREFS_NAME, Context.MODE_PRIVATE)
    }

    override suspend fun putSecret(alias: String, plaintext: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    require(alias.isNotBlank()) { "Secret alias cannot be blank" }
                    if (plaintext.isEmpty()) {
                        prefs.edit().remove(alias).apply()
                    } else {
                        val aead = getOrCreateAead()
                        val ciphertext = aead.encrypt(
                            plaintext.toByteArray(Charsets.UTF_8),
                            alias.toByteArray(Charsets.UTF_8)
                        )
                        val encoded = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
                        prefs.edit().putString(alias, encoded).apply()
                    }
                }
            }
        }

    override suspend fun getSecret(alias: String): Result<String?> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    val encoded = prefs.getString(alias, null) ?: return@runCatching null
                    val ciphertext = Base64.decode(encoded, Base64.NO_WRAP)
                    val aead = getOrCreateAead()
                    val plaintextBytes = aead.decrypt(
                        ciphertext,
                        alias.toByteArray(Charsets.UTF_8)
                    )
                    String(plaintextBytes, Charsets.UTF_8)
                }
            }
        }

    override suspend fun deleteSecret(alias: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    prefs.edit().remove(alias).apply()
                }
            }
        }

    override suspend fun hasSecret(alias: String): Boolean =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                !prefs.getString(alias, null).isNullOrEmpty()
            }
        }

    private fun getOrCreateAead(): Aead {
        cachedAead?.let { return it }
        val created = aeadFactory()
        cachedAead = created
        return created
    }

    companion object {
        private const val VAULT_PREFS_NAME = "madhumangal_encrypted_vault"
        private const val KEYSET_NAME = "madhumangal_tink_keyset"
        private const val KEYSET_PREF_FILE = "madhumangal_tink_keyset_prefs"
        private const val MASTER_KEY_URI = "android-keystore://madhumangal_master_key"

        /** Test-only factory permitting explicit Tink AEAD keyset injection on JVM/Robolectric. */
        fun createWithAeadForTest(context: Context, aead: Aead): TinkCredentialVault {
            return TinkCredentialVault(context = context, aeadFactory = { aead })
        }

        private fun buildAndroidKeystoreAead(context: Context): Aead {
            AeadConfig.register()
            val appCtx = context.applicationContext
            val keysetHandle = runCatching {
                buildKeystoreKeyset(appCtx)
            }.recoverCatching {
                // OEM Keystore invalidation or restored backup keyset mismatch: reset corrupted keyset and retry.
                appCtx.getSharedPreferences(KEYSET_PREF_FILE, Context.MODE_PRIVATE)
                    .edit()
                    .clear()
                    .commit()
                buildKeystoreKeyset(appCtx)
            }.recoverCatching {
                // Fallback to app-private Tink keyset without Android Keystore if OEM Keystore is unavailable.
                AndroidKeysetManager.Builder()
                    .withSharedPref(appCtx, KEYSET_NAME, KEYSET_PREF_FILE)
                    .withKeyTemplate(AeadKeyTemplates.AES256_GCM)
                    .build()
                    .keysetHandle
            }.getOrElse {
                KeysetHandle.generateNew(AeadKeyTemplates.AES256_GCM)
            }
            return keysetHandle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
        }

        private fun buildKeystoreKeyset(appCtx: Context): KeysetHandle =
            AndroidKeysetManager.Builder()
                .withSharedPref(appCtx, KEYSET_NAME, KEYSET_PREF_FILE)
                .withKeyTemplate(AeadKeyTemplates.AES256_GCM)
                .withMasterKeyUri(MASTER_KEY_URI)
                .build()
                .keysetHandle
    }
}
