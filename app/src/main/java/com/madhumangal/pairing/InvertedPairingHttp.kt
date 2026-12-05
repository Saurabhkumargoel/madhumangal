package com.madhumangal.pairing

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets

internal data class HttpParsedRequest(
    val method: String,
    val path: String,
    val headers: Map<String, String>,
    val body: String
)

internal class HttpPayloadTooLargeException : Exception("Request body exceeds 16 KB limit")
internal class HttpBadRequestException(message: String) : Exception(message)

internal object InvertedPairingHttp {

    const val MAX_BODY_BYTES = 16 * 1024
    private const val MAX_HEADER_BYTES = 8 * 1024
    private const val MAX_HEADER_LINES = 64

    fun readRequest(rawIn: InputStream): HttpParsedRequest {
        val input = BufferedInputStream(rawIn)
        val requestLine = readAsciiLine(input)
            ?: throw HttpBadRequestException("Empty request")
        val parts = requestLine.trim().split(' ')
        if (parts.size < 2) throw HttpBadRequestException("Malformed request line")
        val method = parts[0].uppercase()
        val rawPath = parts[1].substringBefore('?')

        val headers = LinkedHashMap<String, String>()
        var headerBytes = 0
        var lineCount = 0
        while (true) {
            val line = readAsciiLine(input) ?: break
            if (line.isEmpty()) break
            lineCount++
            headerBytes += line.length
            if (lineCount > MAX_HEADER_LINES || headerBytes > MAX_HEADER_BYTES) {
                throw HttpBadRequestException("Headers exceed limit")
            }
            val colon = line.indexOf(':')
            if (colon > 0) {
                val name = line.substring(0, colon).trim().lowercase()
                val value = line.substring(colon + 1).trim()
                headers[name] = value
            }
        }

        val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
        if (contentLength < 0) throw HttpBadRequestException("Negative Content-Length")
        if (contentLength > MAX_BODY_BYTES) throw HttpPayloadTooLargeException()

        val bodyBytes = ByteArray(contentLength)
        var offset = 0
        while (offset < contentLength) {
            val read = input.read(bodyBytes, offset, contentLength - offset)
            if (read <= 0) break
            offset += read
        }
        if (offset < contentLength) throw HttpBadRequestException("Truncated body")

        return HttpParsedRequest(
            method = method,
            path = rawPath,
            headers = headers,
            body = String(bodyBytes, StandardCharsets.UTF_8)
        )
    }

    fun writeJson(out: OutputStream, statusCode: Int, jsonBody: String) {
        val reason = when (statusCode) {
            200 -> "OK"
            202 -> "Accepted"
            400 -> "Bad Request"
            403 -> "Forbidden"
            404 -> "Not Found"
            405 -> "Method Not Allowed"
            413 -> "Payload Too Large"
            429 -> "Too Many Requests"
            else -> "Error"
        }
        val bodyBytes = jsonBody.toByteArray(StandardCharsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 ").append(statusCode).append(' ').append(reason).append("\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ").append(bodyBytes.size).append("\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(StandardCharsets.US_ASCII)
        out.write(header)
        out.write(bodyBytes)
        out.flush()
    }

    private fun readAsciiLine(input: BufferedInputStream): String? {
        val buf = ByteArrayOutputStream(128)
        var sawAny = false
        while (true) {
            val b = input.read()
            if (b == -1) return if (sawAny) buf.toString(StandardCharsets.US_ASCII.name()) else null
            sawAny = true
            if (b == '\n'.code) break
            if (b != '\r'.code) {
                buf.write(b)
                if (buf.size() > MAX_HEADER_BYTES) {
                    throw HttpBadRequestException("Header line too long")
                }
            }
        }
        return buf.toString(StandardCharsets.US_ASCII.name())
    }
}
