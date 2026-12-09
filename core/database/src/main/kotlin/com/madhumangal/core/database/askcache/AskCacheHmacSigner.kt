package com.madhumangal.core.database.askcache

import com.madhumangal.core.database.AskCacheEntity
import com.madhumangal.core.pluginapi.security.CredentialVault
import com.madhumangal.core.pluginapi.security.SecretAliases
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Computes and verifies HMAC-SHA256 signatures over canonical AskCacheEntity fields
 * using a local Keystore/Tink-backed secret from CredentialVault.
 */
@Singleton
class AskCacheHmacSigner @Inject constructor(
    private val credentialVault: CredentialVault
) {
    private val keyMutex = Mutex()

    @Volatile
    private var cachedKeyBytes: ByteArray? = null

    suspend fun signEntity(entity: AskCacheEntity): String {
        val keyBytes = getOrCreateKeyBytes()
        return computeHmacHex(entity, keyBytes)
    }

    suspend fun verifyEntity(entity: AskCacheEntity): Boolean {
        if (entity.rowHmacSha256.isBlank()) return false
        val keyBytes = getOrCreateKeyBytes()
        val expectedHex = computeHmacHex(entity, keyBytes)
        return MessageDigest.isEqual(
            expectedHex.toByteArray(Charsets.US_ASCII),
            entity.rowHmacSha256.lowercase(Locale.ROOT).toByteArray(Charsets.US_ASCII)
        )
    }

    private suspend fun getOrCreateKeyBytes(): ByteArray {
        cachedKeyBytes?.let { return it }
        return keyMutex.withLock {
            cachedKeyBytes?.let { return@withLock it }
            val existing = credentialVault.getSecret(SecretAliases.ASK_CACHE_HMAC_KEY).getOrNull()
            val decoded = existing?.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { Base64.getDecoder().decode(raw) }.getOrNull()
            }
            val key = if (decoded != null && decoded.size >= 16) {
                decoded
            } else {
                val fresh = ByteArray(32).also { SecureRandom().nextBytes(it) }
                val encoded = Base64.getEncoder().encodeToString(fresh)
                credentialVault.putSecret(SecretAliases.ASK_CACHE_HMAC_KEY, encoded)
                fresh
            }
            cachedKeyBytes = key
            key
        }
    }

    companion object {
        private const val HMAC_ALGORITHM = "HmacSHA256"

        fun computeHmacHex(entity: AskCacheEntity, keyBytes: ByteArray): String {
            val payload = serializeCanonicalFields(entity)
            val mac = Mac.getInstance(HMAC_ALGORITHM)
            mac.init(SecretKeySpec(keyBytes, HMAC_ALGORITHM))
            val digest = mac.doFinal(payload)
            return digest.joinToString(separator = "") { b -> "%02x".format(Locale.ROOT, b) }
        }

        private fun serializeCanonicalFields(entity: AskCacheEntity): ByteArray {
            val baos = ByteArrayOutputStream(256)
            val dos = DataOutputStream(baos)

            fun writeString(value: String) {
                val bytes = value.toByteArray(Charsets.UTF_8)
                dos.writeInt(bytes.size)
                dos.write(bytes)
            }

            writeString(entity.canonicalQuery)
            writeString(entity.querySha256)
            dos.writeInt(entity.embeddingBlob.size)
            dos.write(entity.embeddingBlob)
            dos.writeInt(entity.embeddingDim)
            writeString(entity.embeddingModelId)
            writeString(entity.sanitizedResponse)
            writeString(entity.trustLevel)
            writeString(entity.approvalState)
            writeString(entity.contextScope)
            dos.writeInt(entity.hitCount)
            dos.writeInt(entity.helpfulUpCount)
            dos.writeInt(entity.helpfulDownCount)
            dos.writeLong(entity.createdAtMs)
            dos.writeLong(entity.lastUsedAtMs)
            dos.writeLong(entity.ttlExpiresAtMs ?: -1L)
            dos.flush()
            return baos.toByteArray()
        }
    }
}
