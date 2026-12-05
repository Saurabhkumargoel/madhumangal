package com.madhumangal.pairing

import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class QrPairPayload(
    val id: String,
    val name: String,
    val sec: String,
    val nonce: String
) {
    companion object {
        private const val SCHEME = "madhu-pair"
        private const val HOST_VERSION = "v1"
        private const val MIN_SECRET_LEN = 8
        private const val MIN_NONCE_LEN = 8

        fun parse(rawUri: String): Result<QrPairPayload> = runCatching {
            val trimmed = rawUri.trim()
            require(trimmed.isNotEmpty()) { "QR payload is blank" }
            val uri = URI(trimmed)
            require(uri.scheme == SCHEME) { "Unsupported scheme: ${uri.scheme}" }
            require(uri.host == HOST_VERSION) { "Unsupported pairing version: ${uri.host}" }

            val params = parseQueryParams(uri.rawQuery.orEmpty())
            val id = params["id"]?.trim().orEmpty()
            val name = params["name"]?.trim().orEmpty()
            val sec = params["sec"]?.trim().orEmpty()
            val nonce = params["n"]?.trim().orEmpty()

            require(id.isNotEmpty() && id.none { it.isISOControl() || it.isWhitespace() }) {
                "Invalid pc_id"
            }
            require(name.isNotEmpty() && name.none { it.isISOControl() }) {
                "Invalid pc_name"
            }
            require(sec.length >= MIN_SECRET_LEN && sec.none { it.isISOControl() || it.isWhitespace() }) {
                "Invalid qr_secret"
            }
            require(nonce.length >= MIN_NONCE_LEN && nonce.none { it.isISOControl() || it.isWhitespace() }) {
                "Invalid pc_nonce"
            }
            QrPairPayload(id = id, name = name, sec = sec, nonce = nonce)
        }

        private fun parseQueryParams(rawQuery: String): Map<String, String> {
            if (rawQuery.isBlank()) return emptyMap()
            val out = LinkedHashMap<String, String>()
            for (pair in rawQuery.split('&')) {
                if (pair.isEmpty()) continue
                val eq = pair.indexOf('=')
                val keyRaw = if (eq >= 0) pair.substring(0, eq) else pair
                val valRaw = if (eq >= 0) pair.substring(eq + 1) else ""
                val key = URLDecoder.decode(keyRaw, StandardCharsets.UTF_8.name())
                val value = URLDecoder.decode(valRaw, StandardCharsets.UTF_8.name())
                if (key.isNotEmpty()) out[key] = value
            }
            return out
        }
    }
}

sealed class ShortCodeSpec {
    data class Hotspot(val pin6: String) : ShortCodeSpec()
    data class LanSubnet(val lastOctet: Int, val pin4: String) : ShortCodeSpec()
}

object InvertedPairingProtocol {

    const val PROTOCOL_ID = "madhu-pair-v1"
    const val DEFAULT_PORT = 9933
    const val PBKDF2_ITERATIONS = 10_000
    const val PBKDF2_KEY_BITS = 256
    private val secureRandom = SecureRandom()

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(StandardCharsets.UTF_8))
        return digest.toHexLower()
    }

    fun hmacSha256Hex(key: String, msg: String): String =
        hmacSha256Hex(key.toByteArray(StandardCharsets.UTF_8), msg)

    fun hmacSha256Hex(key: ByteArray, msg: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(msg.toByteArray(StandardCharsets.UTF_8)).toHexLower()
    }

    fun derivePinKey(pin: String, salt: String): ByteArray {
        val normalizedPin = pin.trim().filter { it.isDigit() }
        require(normalizedPin.isNotEmpty()) { "PIN must contain digits" }
        val spec = PBEKeySpec(
            normalizedPin.toCharArray(),
            salt.toByteArray(StandardCharsets.UTF_8),
            PBKDF2_ITERATIONS,
            PBKDF2_KEY_BITS
        )
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(
            a.toByteArray(StandardCharsets.UTF_8),
            b.toByteArray(StandardCharsets.UTF_8)
        )

    fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean =
        MessageDigest.isEqual(a, b)

    fun formatHotspotCode(pin6: String): String {
        val digits = pin6.filter { it.isDigit() }
        require(digits.length == 6) { "Hotspot PIN must be 6 digits" }
        return "${digits.substring(0, 3)}-${digits.substring(3, 6)}"
    }

    fun formatLanShortCode(lastOctet: Int, pin4: String): String {
        require(lastOctet in 1..254) { "Invalid IPv4 last octet: $lastOctet" }
        val digits = pin4.filter { it.isDigit() }
        require(digits.length == 4) { "LAN short PIN must be 4 digits" }
        return "$lastOctet-$digits"
    }

    fun parseShortCode(raw: String): Result<ShortCodeSpec> = runCatching {
        val cleaned = raw.trim().replace(" ", "")
        if ('-' in cleaned) {
            val parts = cleaned.split('-')
            require(parts.size == 2) { "Invalid short code format" }
            val left = parts[0]
            val right = parts[1]
            if (left.length == 3 && right.length == 3 && left.all { it.isDigit() } && right.all { it.isDigit() }) {
                return@runCatching ShortCodeSpec.Hotspot(left + right)
            }
            val octet = left.toIntOrNull() ?: throw IllegalArgumentException("Invalid IPv4 octet")
            require(octet in 1..254 && right.length == 4 && right.all { it.isDigit() }) {
                "Invalid LAN short code"
            }
            return@runCatching ShortCodeSpec.LanSubnet(octet, right)
        }
        require(cleaned.length == 6 && cleaned.all { it.isDigit() }) {
            "Hotspot code must be 6 digits"
        }
        ShortCodeSpec.Hotspot(cleaned)
    }

    fun computeSasCode(
        phoneId: String,
        pcId: String,
        phoneNonce: String,
        pcNonce: String
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$phoneId|$pcId|$phoneNonce|$pcNonce".toByteArray(StandardCharsets.UTF_8))
        val value = ((digest[0].toInt() and 0xFF) shl 24) or
            ((digest[1].toInt() and 0xFF) shl 16) or
            ((digest[2].toInt() and 0xFF) shl 8) or
            (digest[3].toInt() and 0xFF)
        val unsigned = value.toLong() and 0xFFFFFFFFL
        return String.format(java.util.Locale.US, "%06d", unsigned % 1_000_000L)
    }

    fun generateRandomHex(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        secureRandom.nextBytes(bytes)
        return bytes.toHexLower()
    }

    fun generateDigits(length: Int): String {
        val sb = StringBuilder(length)
        repeat(length) {
            sb.append(secureRandom.nextInt(10))
        }
        return sb.toString()
    }

    fun detectLocalIpv4Address(): String? {
        return runCatching {
            val candidates = mutableListOf<Pair<Int, String>>()
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (ifaces.hasMoreElements()) {
                val ni = ifaces.nextElement()
                if (!ni.isUp || ni.isLoopback) continue
                val name = ni.name.lowercase()
                val addrs = ni.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        val ip = addr.hostAddress ?: continue
                        val priority = when {
                            name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan") -> 0
                            addr.isSiteLocalAddress -> 1
                            else -> 2
                        }
                        candidates += priority to ip
                    }
                }
            }
            candidates.minByOrNull { it.first }?.second
        }.getOrNull()
    }

    fun detectLocalIpv4LastOctet(): Int? {
        val ip = detectLocalIpv4Address() ?: return null
        val last = ip.substringAfterLast('.').toIntOrNull() ?: return null
        return last.takeIf { it in 1..254 }
    }

    private fun ByteArray.toHexLower(): String {
        val hex = CharArray(size * 2)
        val digits = "0123456789abcdef"
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            hex[i * 2] = digits[v ushr 4]
            hex[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(hex)
    }
}
