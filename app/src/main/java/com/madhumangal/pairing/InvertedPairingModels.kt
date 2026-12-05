package com.madhumangal.pairing

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

enum class KnockStatus { PENDING, CODE_VERIFIED, APPROVED, CLAIMED, REJECTED }

data class PairingKnockSnapshot(
    val knockId: String,
    val pcId: String,
    val pcName: String,
    val sasCode: String,
    val mode: String,
    val status: KnockStatus,
    val failedAttempts: Int
)

data class PairedPcOutcome(
    val pcId: String,
    val pcName: String,
    val whitelisted: Boolean,
    val tokenPreview: String
)

sealed class QrApprovalResult {
    data class Approved(val pcId: String, val pcName: String) : QrApprovalResult()
    data class WaitingForLaptopKnock(val pcId: String, val pcName: String) : QrApprovalResult()
    data class Error(val message: String) : QrApprovalResult()
}

internal data class KnockEntry(
    val knockId: String,
    val pcId: String,
    val pcName: String,
    val pcNonce: String,
    val secHash: String,
    val mode: String,
    val challenge: String,
    val salt: String,
    val sasCode: String,
    var status: KnockStatus = KnockStatus.PENDING,
    var failedAttempts: Int = 0,
    var proofKey: ByteArray? = null,
    var issuedToken: String? = null,
    var whitelisted: Boolean = false,
    var approvalInFlight: Boolean = false
)

internal data class PendingQrScan(
    val payload: QrPairPayload,
    val whitelist: Boolean,
    val expiresAtMs: Long
)

internal object PairingJson {
    fun parseObj(raw: String): JsonObject? =
        runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()

    fun str(obj: JsonObject, key: String): String =
        obj[key]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

    fun error(error: String): String =
        buildJsonObject { put("ok", false); put("error", error) }.toString()
}
