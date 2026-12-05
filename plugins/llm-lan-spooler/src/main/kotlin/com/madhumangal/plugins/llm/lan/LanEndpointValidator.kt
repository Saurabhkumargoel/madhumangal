package com.madhumangal.plugins.llm.lan

import java.net.URI

/**
 * Validates LAN OpenAI-compatible inference endpoints.
 * Permits HTTPS for any valid host and cleartext HTTP strictly for local/RFC-1918/mDNS hosts.
 */
object LanEndpointValidator {

    fun validate(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("LAN endpoint URL is blank"))
        }
        val uri = runCatching { URI(trimmed) }.getOrElse { err ->
            return Result.failure(IllegalArgumentException("Malformed LAN URL: ${err.message}"))
        }
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase()?.trim('[', ']').orEmpty()
        if (host.isBlank()) {
            return Result.failure(IllegalArgumentException("LAN endpoint URL must include a host"))
        }

        return when (scheme) {
            "https" -> Result.success(trimmed)
            "http" -> {
                if (isLocalOrPrivateHost(host)) {
                    Result.success(trimmed)
                } else {
                    Result.failure(
                        SecurityException("Cleartext HTTP is forbidden for non-local host: $host")
                    )
                }
            }
            else -> Result.failure(IllegalArgumentException("Unsupported URL scheme: $scheme"))
        }
    }

    fun isLocalOrPrivateHost(rawHost: String): Boolean {
        val host = rawHost.trim().lowercase().trim('[', ']')
        if (host.isBlank()) return false
        if (host == "localhost" || host == "127.0.0.1" || host == "::1") return true
        if (host.endsWith(".local")) return true
        return isRfc1918Ipv4(host)
    }

    private fun isRfc1918Ipv4(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val first = octets[0]
        val second = octets[1]
        return when {
            first == 10 -> true
            first == 172 && second in 16..31 -> true
            first == 192 && second == 168 -> true
            else -> false
        }
    }
}
