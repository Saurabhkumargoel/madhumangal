package com.madhumangal.pairing

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

class InvertedPairingServer(
    val phoneId: String = InvertedPairingProtocol.generateRandomHex(8),
    val phoneName: String = "Madhumangal-Phone",
    private val port: Int = InvertedPairingProtocol.DEFAULT_PORT,
    private val timeoutSeconds: Int = 120,
    private val autoStopAfterClaimMs: Long = 1_500L,
    private val isPcWhitelisted: (String) -> Boolean = { false },
    private val persistPairing: (pcId: String, pcName: String, token: String, whitelisted: Boolean, onDone: () -> Unit) -> Unit =
        { _, _, _, _, onDone -> onDone() }
) {
    private val lock = Any()
    private val knocksMap = ConcurrentHashMap<String, KnockEntry>()
    @Volatile private var pendingQrScan: PendingQrScan? = null
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var workerPool: ExecutorService? = null
    @Volatile private var scheduler: ScheduledExecutorService? = null
    @Volatile private var acceptThread: Thread? = null

    val phoneNonce: String = InvertedPairingProtocol.generateRandomHex(12)
    private var hotspotPin6: String = InvertedPairingProtocol.generateDigits(6)
    private var lanPin4: String = InvertedPairingProtocol.generateDigits(4)

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()
    private val _actualPort = MutableStateFlow(0)
    val actualPort: StateFlow<Int> = _actualPort.asStateFlow()
    private val _remainingSeconds = MutableStateFlow(timeoutSeconds)
    val remainingSeconds: StateFlow<Int> = _remainingSeconds.asStateFlow()
    private val _hotspotCode = MutableStateFlow(InvertedPairingProtocol.formatHotspotCode(hotspotPin6))
    val hotspotCode: StateFlow<String> = _hotspotCode.asStateFlow()
    private val _localIp = MutableStateFlow<String?>(null)
    val localIp: StateFlow<String?> = _localIp.asStateFlow()
    private val _lanShortCode = MutableStateFlow("0-$lanPin4")
    val lanShortCode: StateFlow<String> = _lanShortCode.asStateFlow()
    private val _knocks = MutableStateFlow<List<PairingKnockSnapshot>>(emptyList())
    val knocks: StateFlow<List<PairingKnockSnapshot>> = _knocks.asStateFlow()
    private val _pairedOutcome = MutableStateFlow<PairedPcOutcome?>(null)
    val pairedOutcome: StateFlow<PairedPcOutcome?> = _pairedOutcome.asStateFlow()
    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun start(): Result<Int> = runCatching {
        synchronized(lock) {
            if (_isRunning.value) return@runCatching _actualPort.value
            refreshCodes()
            val ss = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(InetAddress.getByName("0.0.0.0"), port), 16)
            }
            serverSocket = ss
            _actualPort.value = ss.localPort
            _remainingSeconds.value = timeoutSeconds
            _lastError.value = null
            _isRunning.value = true

            val pool = Executors.newFixedThreadPool(4).also { workerPool = it }
            val sched = Executors.newSingleThreadScheduledExecutor().also { scheduler = it }
            sched.scheduleAtFixedRate({
                val next = _remainingSeconds.value - 1
                _remainingSeconds.value = next.coerceAtLeast(0)
                if (next <= 0) stop()
            }, 1L, 1L, TimeUnit.SECONDS)

            acceptThread = Thread({
                while (_isRunning.value && !ss.isClosed) {
                    try {
                        val client = ss.accept()
                        pool.execute { handleClient(client) }
                    } catch (_: SocketException) {
                        break
                    } catch (e: Exception) {
                        if (_isRunning.value) _lastError.value = e.message
                    }
                }
            }, "InvertedPairingAccept").apply { isDaemon = true; start() }
            ss.localPort
        }
    }.onFailure { err ->
        val msg = err.message?.takeIf { it.isNotBlank() } ?: err::class.java.simpleName
        _lastError.value = "Bind failed on :$port ($msg)"
    }

    fun stop() {
        val threadToJoin: Thread?
        val poolToAwait: ExecutorService?
        synchronized(lock) {
            _isRunning.value = false
            runCatching { serverSocket?.close() }
            serverSocket = null
            runCatching { scheduler?.shutdownNow() }
            scheduler = null
            poolToAwait = workerPool
            runCatching { poolToAwait?.shutdownNow() }
            workerPool = null
            threadToJoin = acceptThread
            acceptThread = null
        }
        if (threadToJoin != null && Thread.currentThread() !== threadToJoin) {
            runCatching { threadToJoin.join(1_000) }
        }
        if (poolToAwait != null) {
            runCatching { poolToAwait.awaitTermination(500, TimeUnit.MILLISECONDS) }
        }
    }

    fun approveQrPayload(payload: QrPairPayload, whitelist: Boolean): QrApprovalResult {
        val expectedHash = InvertedPairingProtocol.sha256Hex(payload.sec)
        val matched: KnockEntry?
        synchronized(lock) {
            val matching = knocksMap.values.filter {
                it.pcId == payload.id && it.secHash.equals(expectedHash, ignoreCase = true)
            }
            matching.firstOrNull { it.status == KnockStatus.APPROVED || it.status == KnockStatus.CLAIMED }
                ?.let { return QrApprovalResult.Approved(it.pcId, it.pcName) }
            matched = matching.firstOrNull { it.status == KnockStatus.PENDING && !it.approvalInFlight }
                ?.also { it.approvalInFlight = true }
        }
        if (matched == null) {
            pendingQrScan = PendingQrScan(payload, whitelist, System.currentTimeMillis() + 30_000L)
            return QrApprovalResult.WaitingForLaptopKnock(payload.id, payload.name)
        }
        issueTokenAndApprove(matched, payload.sec.toByteArray(StandardCharsets.UTF_8), whitelist)
        return QrApprovalResult.Approved(matched.pcId, matched.pcName)
    }

    fun approveCodeKnock(knockId: String, whitelist: Boolean): Boolean {
        val entry = knocksMap[knockId] ?: return false
        val key = synchronized(lock) {
            if (entry.status != KnockStatus.CODE_VERIFIED || entry.approvalInFlight) return false
            entry.approvalInFlight = true
            entry.proofKey
        } ?: return false
        issueTokenAndApprove(entry, key, whitelist)
        return true
    }

    fun rejectKnock(knockId: String) {
        synchronized(lock) {
            knocksMap[knockId]?.let {
                it.status = KnockStatus.REJECTED
                it.issuedToken = null
            }
        }
        publishKnocks()
    }

    private fun refreshCodes() {
        hotspotPin6 = InvertedPairingProtocol.generateDigits(6)
        lanPin4 = InvertedPairingProtocol.generateDigits(4)
        _hotspotCode.value = InvertedPairingProtocol.formatHotspotCode(hotspotPin6)
        val ip = InvertedPairingProtocol.detectLocalIpv4Address()
        _localIp.value = ip
        val octet = ip?.substringAfterLast('.')?.toIntOrNull()?.takeIf { it in 1..254 } ?: 0
        _lanShortCode.value = if (octet > 0) InvertedPairingProtocol.formatLanShortCode(octet, lanPin4) else "0-$lanPin4"
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            runCatching {
                s.soTimeout = 5_000
                val req = InvertedPairingHttp.readRequest(s.getInputStream())
                val out = s.getOutputStream()
                val (code, body) = when {
                    req.method == "GET" && req.path == "/v1/pair/hello" -> 200 to handleHello()
                    req.method == "POST" && req.path == "/v1/pair/knock" -> handleKnock(req.body)
                    req.method == "POST" && req.path == "/v1/pair/verify-code" -> handleVerifyCode(req.body)
                    req.method == "GET" && req.path.startsWith("/v1/pair/claim/") ->
                        handleClaim(req.path.removePrefix("/v1/pair/claim/").trim(), req.headers["x-pair-proof"].orEmpty())
                    else -> 404 to PairingJson.error("not_found")
                }
                InvertedPairingHttp.writeJson(out, code, body)
            }.onFailure { err ->
                runCatching {
                    val code = if (err is HttpPayloadTooLargeException) 413 else 400
                    InvertedPairingHttp.writeJson(s.getOutputStream(), code, PairingJson.error(err.message ?: "bad_request"))
                }
            }
        }
    }

    private fun handleHello(): String = buildJsonObject {
        put("ok", true); put("protocol", InvertedPairingProtocol.PROTOCOL_ID)
        put("phone_id", phoneId); put("phone_name", phoneName)
        put("phone_nonce", phoneNonce); put("mode", "qr|code")
    }.toString()

    private fun handleKnock(rawBody: String): Pair<Int, String> {
        val obj = PairingJson.parseObj(rawBody) ?: return 400 to PairingJson.error("invalid_json")
        val pcId = PairingJson.str(obj, "pc_id")
        val pcName = PairingJson.str(obj, "pc_name").ifBlank { pcId }
        val pcNonce = PairingJson.str(obj, "pc_nonce")
        val secHash = PairingJson.str(obj, "sec_hash")
        val mode = PairingJson.str(obj, "mode").ifBlank { if (secHash.isNotBlank()) "qr" else "code" }
        if (pcId.isBlank() || pcNonce.isBlank() || (mode == "qr" && secHash.isBlank())) {
            return 400 to PairingJson.error("missing_fields")
        }
        if (knocksMap.size >= 32) {
            knocksMap.entries.removeIf { it.value.status == KnockStatus.CLAIMED || it.value.status == KnockStatus.REJECTED }
        }
        val entry = KnockEntry(
            knockId = InvertedPairingProtocol.generateRandomHex(12),
            pcId = pcId, pcName = pcName, pcNonce = pcNonce, secHash = secHash, mode = mode,
            challenge = InvertedPairingProtocol.generateRandomHex(16),
            salt = InvertedPairingProtocol.generateRandomHex(16),
            sasCode = InvertedPairingProtocol.computeSasCode(phoneId, pcId, phoneNonce, pcNonce)
        )
        knocksMap[entry.knockId] = entry
        checkPendingQrScan(entry)
        publishKnocks()
        return 200 to buildJsonObject {
            put("ok", true); put("knock_id", entry.knockId)
            put("challenge", entry.challenge); put("salt", entry.salt); put("sas_code", entry.sasCode)
        }.toString()
    }

    private fun checkPendingQrScan(entry: KnockEntry) {
        val scan = pendingQrScan ?: return
        if (System.currentTimeMillis() > scan.expiresAtMs) { pendingQrScan = null; return }
        val expectedHash = InvertedPairingProtocol.sha256Hex(scan.payload.sec)
        if (entry.pcId == scan.payload.id && entry.secHash.equals(expectedHash, ignoreCase = true)) {
            pendingQrScan = null
            issueTokenAndApprove(entry, scan.payload.sec.toByteArray(StandardCharsets.UTF_8), scan.whitelist)
        }
    }

    private fun handleVerifyCode(rawBody: String): Pair<Int, String> {
        val obj = PairingJson.parseObj(rawBody) ?: return 400 to PairingJson.error("invalid_json")
        val entry = knocksMap[PairingJson.str(obj, "knock_id")] ?: return 404 to PairingJson.error("unknown_knock")
        val proof = PairingJson.str(obj, "proof")
        val matchedKey: ByteArray = synchronized(lock) {
            if (entry.failedAttempts >= MAX_CODE_ATTEMPTS) return 429 to PairingJson.error("locked_out")
            val msg = entry.challenge + entry.pcId
            val k6 = InvertedPairingProtocol.derivePinKey(hotspotPin6, entry.salt)
            val k4 = InvertedPairingProtocol.derivePinKey(lanPin4, entry.salt)
            when {
                InvertedPairingProtocol.constantTimeEquals(proof, InvertedPairingProtocol.hmacSha256Hex(k6, msg)) -> k6
                InvertedPairingProtocol.constantTimeEquals(proof, InvertedPairingProtocol.hmacSha256Hex(k4, msg)) -> k4
                else -> {
                    entry.failedAttempts++
                    publishKnocks()
                    val code = if (entry.failedAttempts >= MAX_CODE_ATTEMPTS) 429 else 403
                    return code to PairingJson.error(if (code == 429) "locked_out" else "invalid_proof")
                }
            }
        }
        if (isPcWhitelisted(entry.pcId)) {
            val shouldApprove = synchronized(lock) {
                val busy = entry.status == KnockStatus.APPROVED || entry.status == KnockStatus.CLAIMED || entry.approvalInFlight
                if (!busy) entry.approvalInFlight = true
                !busy
            }
            if (shouldApprove) issueTokenAndApprove(entry, matchedKey, whitelist = true)
            return 200 to buildJsonObject { put("ok", true); put("status", "approved") }.toString()
        }
        synchronized(lock) { entry.proofKey = matchedKey; entry.status = KnockStatus.CODE_VERIFIED }
        publishKnocks()
        return 200 to buildJsonObject { put("ok", true); put("status", "code_verified") }.toString()
    }

    private fun handleClaim(knockId: String, providedProof: String): Pair<Int, String> {
        val entry = knocksMap[knockId] ?: return 404 to PairingJson.error("unknown_knock")
        synchronized(lock) {
            return when (entry.status) {
                KnockStatus.REJECTED -> 403 to buildJsonObject { put("status", "rejected") }.toString()
                KnockStatus.PENDING, KnockStatus.CODE_VERIFIED -> 202 to buildJsonObject { put("status", "pending") }.toString()
                KnockStatus.CLAIMED -> {
                    val key = entry.proofKey
                    if (key != null && !verifyClaimProof(entry, key, providedProof)) 403 to PairingJson.error("invalid_proof")
                    else 200 to buildJsonObject { put("status", "claimed") }.toString()
                }
                KnockStatus.APPROVED -> {
                    val key = entry.proofKey ?: return 403 to PairingJson.error("missing_key")
                    if (!verifyClaimProof(entry, key, providedProof)) return 403 to PairingJson.error("invalid_proof")
                    val token = entry.issuedToken ?: return 200 to buildJsonObject { put("status", "claimed") }.toString()
                    val whitelisted = entry.whitelisted
                    entry.status = KnockStatus.CLAIMED
                    entry.issuedToken = null
                    publishKnocks()
                    if (autoStopAfterClaimMs > 0L) {
                        runCatching { scheduler?.schedule({ stop() }, autoStopAfterClaimMs, TimeUnit.MILLISECONDS) }
                    }
                    200 to buildJsonObject {
                        put("status", "approved"); put("token", token); put("whitelisted", whitelisted)
                        put("phone_id", phoneId); put("phone_name", phoneName)
                    }.toString()
                }
            }
        }
    }

    private fun verifyClaimProof(entry: KnockEntry, key: ByteArray, providedProof: String): Boolean {
        if (providedProof.isBlank()) return false
        val expected = InvertedPairingProtocol.hmacSha256Hex(key, entry.knockId + entry.pcNonce)
        return InvertedPairingProtocol.constantTimeEquals(providedProof.lowercase(), expected)
    }

    private fun issueTokenAndApprove(entry: KnockEntry, proofKey: ByteArray, whitelist: Boolean) {
        val token = InvertedPairingProtocol.generateRandomHex(32)
        persistPairing(entry.pcId, entry.pcName, token, whitelist) {
            synchronized(lock) {
                entry.proofKey = proofKey; entry.issuedToken = token
                entry.whitelisted = whitelist; entry.status = KnockStatus.APPROVED
                entry.approvalInFlight = false
            }
            _pairedOutcome.value = PairedPcOutcome(entry.pcId, entry.pcName, whitelist, token.take(8) + "...")
            publishKnocks()
        }
    }

    private fun publishKnocks() {
        _knocks.value = knocksMap.values.map {
            PairingKnockSnapshot(it.knockId, it.pcId, it.pcName, it.sasCode, it.mode, it.status, it.failedAttempts)
        }
    }

    companion object { const val MAX_CODE_ATTEMPTS = 3 }
}
