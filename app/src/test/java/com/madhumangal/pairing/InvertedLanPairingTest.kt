package com.madhumangal.pairing

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

class InvertedLanPairingTest {

    @Test(timeout = 15_000)
    fun qrUriParsingAndShortCodeHelpersValidateInputs() {
        val valid = "madhu-pair://v1?id=pc-01&name=My%20Laptop&sec=secret123456&n=nonce12345"
        val parsed = QrPairPayload.parse(valid).getOrThrow()
        assertEquals("pc-01", parsed.id)
        assertEquals("My Laptop", parsed.name)
        assertEquals("secret123456", parsed.sec)
        assertEquals("nonce12345", parsed.nonce)

        assertTrue(QrPairPayload.parse("").isFailure)
        assertTrue(QrPairPayload.parse("http://v1?id=a&name=b&sec=12345678&n=12345678").isFailure)
        assertTrue(QrPairPayload.parse("madhu-pair://v2?id=a&name=b&sec=12345678&n=12345678").isFailure)
        assertTrue(QrPairPayload.parse("madhu-pair://v1?id=a&name=b&sec=short&n=12345678").isFailure)
        assertTrue(QrPairPayload.parse("madhu-pair://v1?id=a&sec=12345678&n=12345678").isFailure)

        assertEquals("482-915", InvertedPairingProtocol.formatHotspotCode("482915"))
        assertEquals("104-4829", InvertedPairingProtocol.formatLanShortCode(104, "4829"))
        assertEquals(ShortCodeSpec.Hotspot("482915"), InvertedPairingProtocol.parseShortCode("482-915").getOrThrow())
        assertEquals(ShortCodeSpec.LanSubnet(104, "4829"), InvertedPairingProtocol.parseShortCode("104-4829").getOrThrow())
        assertTrue(InvertedPairingProtocol.parseShortCode("999-4829").isFailure)

        val sas = InvertedPairingProtocol.computeSasCode("ph1", "pc1", "pn1", "cn1")
        assertEquals(6, sas.length)
        assertTrue(sas.all { it.isDigit() })
    }

    @Test(timeout = 15_000)
    fun qrModeLoopbackSingleClaimAndBadProofRejection() {
        var persistedToken = ""
        var persistedWhitelist = false
        val server = InvertedPairingServer(
            phoneId = "phone-qr-1",
            phoneName = "Pixel-Test",
            port = 0,
            autoStopAfterClaimMs = 0L,
            persistPairing = { _, _, token, whitelisted, onDone ->
                persistedToken = token
                persistedWhitelist = whitelisted
                onDone()
            }
        )
        val port = server.start().getOrThrow()
        try {
            val base = "http://127.0.0.1:$port"
            val (helloCode, helloBody) = httpGet(base, "/v1/pair/hello")
            assertEquals(200, helloCode)
            assertEquals("madhu-pair-v1", parseJson(helloBody)["protocol"]?.jsonPrimitive?.contentOrNull)

            val qrSecret = "super_secret_qr_key_01"
            val pcNonce = "pc_nonce_9988"
            val knockPayload = """{"pc_id":"pc-9","pc_name":"Workstation","pc_nonce":"$pcNonce","sec_hash":"${InvertedPairingProtocol.sha256Hex(qrSecret)}"}"""
            val (kCode, kBody) = httpPost(base, "/v1/pair/knock", knockPayload)
            assertEquals(200, kCode)
            val knockId = parseJson(kBody)["knock_id"]!!.jsonPrimitive.content

            val validProof = InvertedPairingProtocol.hmacSha256Hex(qrSecret, knockId + pcNonce)
            val (pendCode, pendBody) = httpGet(base, "/v1/pair/claim/$knockId", mapOf("X-Pair-Proof" to validProof))
            assertEquals(202, pendCode)
            assertEquals("pending", parseJson(pendBody)["status"]?.jsonPrimitive?.contentOrNull)

            val scanned = QrPairPayload.parse("madhu-pair://v1?id=pc-9&name=Workstation&sec=$qrSecret&n=$pcNonce").getOrThrow()
            val approval = server.approveQrPayload(scanned, whitelist = true)
            assertTrue(approval is QrApprovalResult.Approved)
            assertTrue(persistedToken.length == 64)
            assertTrue(persistedWhitelist)

            val (badCode, _) = httpGet(base, "/v1/pair/claim/$knockId", mapOf("X-Pair-Proof" to "deadbeef"))
            assertEquals(403, badCode)

            val (okCode, okBody) = httpGet(base, "/v1/pair/claim/$knockId", mapOf("X-Pair-Proof" to validProof))
            assertEquals(200, okCode)
            val okJson = parseJson(okBody)
            assertEquals("approved", okJson["status"]?.jsonPrimitive?.contentOrNull)
            assertEquals(persistedToken, okJson["token"]?.jsonPrimitive?.contentOrNull)
            assertEquals(true, okJson["whitelisted"]?.jsonPrimitive?.booleanOrNull)

            val (secondCode, secondBody) = httpGet(base, "/v1/pair/claim/$knockId", mapOf("X-Pair-Proof" to validProof))
            assertEquals(200, secondCode)
            val secondJson = parseJson(secondBody)
            assertEquals("claimed", secondJson["status"]?.jsonPrimitive?.contentOrNull)
            assertNull(secondJson["token"])
        } finally {
            server.stop()
        }
    }

    @Test(timeout = 15_000)
    fun serverRestartsCleanlyOnSamePortWithReuseAddress() {
        val server1 = InvertedPairingServer(port = 0, autoStopAfterClaimMs = 0L)
        val boundPort = server1.start().getOrThrow()
        assertTrue(server1.isRunning.value)
        assertNull(server1.lastError.value)
        val (code1, _) = httpGet("http://127.0.0.1:$boundPort", "/v1/pair/hello")
        assertEquals(200, code1)
        server1.stop()

        val server2 = InvertedPairingServer(port = boundPort, autoStopAfterClaimMs = 0L)
        try {
            val reboundPort = server2.start().getOrThrow()
            assertEquals(boundPort, reboundPort)
            assertTrue(server2.isRunning.value)
            val (code2, _) = httpGet("http://127.0.0.1:$reboundPort", "/v1/pair/hello")
            assertEquals(200, code2)
        } finally {
            server2.stop()
        }
    }

    @Test(timeout = 15_000)
    fun manualShortCodeModeEnforcesLockoutAndSingleClaim() {
        var persistedToken = ""
        val server = InvertedPairingServer(
            phoneId = "phone-code-1",
            phoneName = "Pixel-Test",
            port = 0,
            autoStopAfterClaimMs = 0L,
            persistPairing = { _, _, token, _, onDone ->
                persistedToken = token
                onDone()
            }
        )
        val port = server.start().getOrThrow()
        try {
            val base = "http://127.0.0.1:$port"
            val pcId = "pc-code-1"
            val pcNonce = "nonce_code_11"

            // 1. Test 3 wrong PIN attempts trigger 429 lockout
            val (_, badKnockBody) = httpPost(
                base,
                "/v1/pair/knock",
                """{"pc_id":"$pcId","pc_name":"WinBox","pc_nonce":"$pcNonce","mode":"code"}"""
            )
            val badKnockId = parseJson(badKnockBody)["knock_id"]!!.jsonPrimitive.content
            assertEquals(403, httpPost(base, "/v1/pair/verify-code", """{"knock_id":"$badKnockId","proof":"bad1"}""").first)
            assertEquals(403, httpPost(base, "/v1/pair/verify-code", """{"knock_id":"$badKnockId","proof":"bad2"}""").first)
            assertEquals(429, httpPost(base, "/v1/pair/verify-code", """{"knock_id":"$badKnockId","proof":"bad3"}""").first)

            // 2. Test valid PBKDF2/HMAC proof + phone approve + single claim
            val (_, okKnockBody) = httpPost(
                base,
                "/v1/pair/knock",
                """{"pc_id":"$pcId","pc_name":"WinBox","pc_nonce":"$pcNonce","mode":"code"}"""
            )
            val kJson = parseJson(okKnockBody)
            val knockId = kJson["knock_id"]!!.jsonPrimitive.content
            val challenge = kJson["challenge"]!!.jsonPrimitive.content
            val salt = kJson["salt"]!!.jsonPrimitive.content

            val pin6 = server.hotspotCode.value.replace("-", "")
            val pinKey = InvertedPairingProtocol.derivePinKey(pin6, salt)
            val verifyProof = InvertedPairingProtocol.hmacSha256Hex(pinKey, challenge + pcId)
            val (vCode, vBody) = httpPost(base, "/v1/pair/verify-code", """{"knock_id":"$knockId","proof":"$verifyProof"}""")
            assertEquals(200, vCode)
            assertEquals("code_verified", parseJson(vBody)["status"]?.jsonPrimitive?.contentOrNull)

            assertTrue(server.approveCodeKnock(knockId, whitelist = false))

            val claimProof = InvertedPairingProtocol.hmacSha256Hex(pinKey, knockId + pcNonce)
            val (cCode, cBody) = httpGet(base, "/v1/pair/claim/$knockId", mapOf("X-Pair-Proof" to claimProof))
            assertEquals(200, cCode)
            val cJson = parseJson(cBody)
            assertEquals("approved", cJson["status"]?.jsonPrimitive?.contentOrNull)
            assertEquals(persistedToken, cJson["token"]?.jsonPrimitive?.contentOrNull)
            assertFalse(cJson["whitelisted"]?.jsonPrimitive?.booleanOrNull ?: true)
        } finally {
            server.stop()
        }
    }

    @Test(timeout = 15_000)
    fun serverRestartsCleanlyOnSamePortWithReuseAddress() {
        val server1 = InvertedPairingServer(port = 0, autoStopAfterClaimMs = 0L)
        val boundPort = server1.start().getOrThrow()
        assertTrue(server1.isRunning.value)
        assertNull(server1.lastError.value)
        val (code1, _) = httpGet("http://127.0.0.1:$boundPort", "/v1/pair/hello")
        assertEquals(200, code1)
        server1.stop()

        val server2 = InvertedPairingServer(port = boundPort, autoStopAfterClaimMs = 0L)
        try {
            val reboundPort = server2.start().getOrThrow()
            assertEquals(boundPort, reboundPort)
            assertTrue(server2.isRunning.value)
            val (code2, _) = httpGet("http://127.0.0.1:$reboundPort", "/v1/pair/hello")
            assertEquals(200, code2)
        } finally {
            server2.stop()
        }
    }

    private fun parseJson(raw: String) = Json.parseToJsonElement(raw).jsonObject

    private fun httpGet(base: String, path: String, headers: Map<String, String> = emptyMap()): Pair<Int, String> {
        val conn = (URL("$base$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 3000
            readTimeout = 3000
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return readResponse(conn)
    }

    private fun httpPost(base: String, path: String, body: String): Pair<Int, String> {
        val conn = (URL("$base$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 3000
            readTimeout = 3000
            setRequestProperty("Content-Type", "application/json")
        }
        OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { it.write(body) }
        return readResponse(conn)
    }

    private fun readResponse(conn: HttpURLConnection): Pair<Int, String> = try {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.let { BufferedReader(InputStreamReader(it, StandardCharsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
        code to text
    } finally {
        conn.disconnect()
    }
}
