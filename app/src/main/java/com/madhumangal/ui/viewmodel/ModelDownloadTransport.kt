package com.madhumangal.ui.viewmodel

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.isActive

internal data class DownloadResult(
    val completed: Boolean,
    val totalBytes: Long
)

internal object ModelDownloadTransport {

    private const val MAX_REDIRECTS = 6

    fun openFollowingRedirects(
        initialUrl: String,
        hfToken: String,
        existingBytes: Long,
        modelId: String,
        activeConnections: ConcurrentHashMap<String, HttpURLConnection>
    ): Pair<HttpURLConnection, Int> {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects < MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 35_000
                readTimeout = 60_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Madhumangal)")
                if (hfToken.isNotBlank() && (currentUrl.contains("huggingface.co") || currentUrl.contains("hf.co"))) {
                    setRequestProperty("Authorization", "Bearer $hfToken")
                }
                if (existingBytes > 0) {
                    setRequestProperty("Range", "bytes=$existingBytes-")
                }
            }
            activeConnections[modelId] = conn
            conn.connect()
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (!location.isNullOrEmpty()) {
                    currentUrl = if (location.startsWith("http://") || location.startsWith("https://")) {
                        location
                    } else {
                        URL(URL(currentUrl), location).toString()
                    }
                    redirects++
                    continue
                }
            }
            return conn to code
        }
        throw IOException("Too many redirects while connecting to $initialUrl")
    }

    suspend fun streamToPartFile(
        conn: HttpURLConnection,
        partFile: File,
        existingBytes: Long,
        responseCode: Int,
        pauseFlag: AtomicBoolean,
        coroutineContext: CoroutineContext,
        onPaused: (downloadedBytes: Long, totalBytes: Long) -> Unit,
        onProgress: suspend (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): DownloadResult {
        val isRangeAccepted = responseCode == 206
        val serverContentLength = conn.contentLengthLong
        val totalBytes = if (isRangeAccepted && serverContentLength > 0) {
            existingBytes + serverContentLength
        } else if (serverContentLength > 0) {
            serverContentLength
        } else {
            existingBytes.coerceAtLeast(1L)
        }
        val append = isRangeAccepted && existingBytes > 0
        var downloadedBytes = if (append) existingBytes else 0L

        onProgress(downloadedBytes, totalBytes)

        conn.inputStream.use { input ->
            FileOutputStream(partFile, append).use { output ->
                val buffer = ByteArray(32768)
                var read: Int
                var lastReportTime = System.currentTimeMillis()
                while (input.read(buffer).also { read = it } != -1) {
                    if (pauseFlag.get()) {
                        onPaused(downloadedBytes, totalBytes)
                        return DownloadResult(completed = false, totalBytes = totalBytes)
                    }
                    if (!coroutineContext.isActive) {
                        return DownloadResult(completed = false, totalBytes = totalBytes)
                    }
                    output.write(buffer, 0, read)
                    downloadedBytes += read
                    val now = System.currentTimeMillis()
                    if (now - lastReportTime > 200) {
                        lastReportTime = now
                        onProgress(downloadedBytes, totalBytes)
                    }
                }
            }
        }
        return DownloadResult(completed = true, totalBytes = totalBytes)
    }

    fun extractZipToDirectory(zipFile: File, targetDir: File): Int {
        targetDir.mkdirs()
        var entriesCount = 0
        java.util.zip.ZipInputStream(zipFile.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val relPath = entry.name.substringAfter('/')
                if (relPath.isNotEmpty()) {
                    val outFile = File(targetDir, relPath)
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().use { out -> zis.copyTo(out) }
                        entriesCount++
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return entriesCount
    }
}
