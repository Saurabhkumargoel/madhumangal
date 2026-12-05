package com.madhumangal.ui.viewmodel

import com.madhumangal.plugins.stt.vosk.VoskModelLocator
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipInputStream
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.isActive

internal data class DownloadResult(
    val completed: Boolean,
    val totalBytes: Long
)

internal object ModelDownloadTransport {

    private const val MAX_REDIRECTS = 6

    fun partFileFor(modelsDir: File, modelId: String, isZipArchive: Boolean): File =
        File(modelsDir, if (isZipArchive) "$modelId.zip.part" else "$modelId.bin.part")

    fun stagingDirFor(modelsDir: File, modelId: String): File =
        File(modelsDir, "$modelId.tmp")

    fun cleanupStaleDownloadArtifacts(modelsDir: File, modelId: String) {
        modelsDir.listFiles()
            ?.filter { file ->
                file.name == "$modelId.zip.part" ||
                    file.name == "$modelId.bin.part" ||
                    file.name == "$modelId.part.zip" ||
                    file.name == "$modelId.part.bin" ||
                    file.name == "$modelId.tmp"
            }
            ?.forEach { artifact ->
                runCatching {
                    if (artifact.isDirectory) artifact.deleteRecursively() else artifact.delete()
                }
            }
    }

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
        val totalBytes = when {
            isRangeAccepted && serverContentLength > 0 -> existingBytes + serverContentLength
            serverContentLength > 0 -> serverContentLength
            isRangeAccepted -> existingBytes.coerceAtLeast(1L)
            else -> -1L
        }

        // If server returned HTTP 200 (did not accept Range), delete stale partial bytes first.
        val append = isRangeAccepted && existingBytes > 0
        if (!append && partFile.exists()) {
            partFile.delete()
        }
        partFile.parentFile?.mkdirs()

        var downloadedBytes = if (append) existingBytes else 0L
        onProgress(downloadedBytes, totalBytes.coerceAtLeast(1L))

        conn.inputStream.use { input ->
            FileOutputStream(partFile, append).use { output ->
                val buffer = ByteArray(32768)
                var read: Int
                var lastReportTime = System.currentTimeMillis()
                while (input.read(buffer).also { read = it } != -1) {
                    if (pauseFlag.get()) {
                        onPaused(downloadedBytes, totalBytes.coerceAtLeast(downloadedBytes))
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
                        onProgress(downloadedBytes, totalBytes.coerceAtLeast(downloadedBytes))
                    }
                }
            }
        }

        if (totalBytes > 0 && partFile.length() != totalBytes) {
            partFile.delete()
            throw IOException("Downloaded size mismatch for ${partFile.name}: got ${partFile.length()} bytes, expected $totalBytes")
        }

        return DownloadResult(completed = true, totalBytes = partFile.length().coerceAtLeast(totalBytes))
    }

    /**
     * Resolves a ZIP entry path safely inside [targetDir], throwing [SecurityException]
     * on any Zip Slip traversal attempt.
     */
    fun resolveSafeZipEntryFile(targetDir: File, rawEntryName: String): File? {
        val cleanEntry = rawEntryName.replace('\\', '/').trimStart('/')
        if (cleanEntry.isEmpty()) return null

        val destCanonical = targetDir.canonicalFile
        val outFile = File(destCanonical, cleanEntry)
        val outCanonical = outFile.canonicalFile
        val destPrefix = destCanonical.path.let { if (it.endsWith(File.separator)) it else "$it${File.separator}" }
        if (outCanonical != destCanonical && !outCanonical.path.startsWith(destPrefix)) {
            throw SecurityException("Zip Slip blocked for entry: $rawEntryName")
        }
        return outCanonical
    }

    fun extractZipToDirectory(zipFile: File, targetDir: File): Int {
        targetDir.mkdirs()
        var entriesCount = 0
        ZipInputStream(zipFile.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val outFile = resolveSafeZipEntryFile(targetDir, entry.name)
                if (outFile != null && outFile != targetDir.canonicalFile) {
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

    /**
     * Extracts [zipFile] into [stagingDir], validates Kaldi layout (`am && conf && graph`) when
     * [requireKaldiValidation] is true, deletes any existing [targetDir], and atomically promotes
     * the validated directory to [targetDir].
     */
    fun installZipModelAtomic(
        zipFile: File,
        stagingDir: File,
        targetDir: File,
        requireKaldiValidation: Boolean = true
    ): Int {
        if (stagingDir.exists()) stagingDir.deleteRecursively()
        val entriesCount = extractZipToDirectory(zipFile, stagingDir)
        if (entriesCount == 0) {
            stagingDir.deleteRecursively()
            throw IOException("Archive contained zero model files")
        }

        val sourceToPromote = if (requireKaldiValidation) {
            VoskModelLocator.findValidModelDir(stagingDir, maxDepth = 3)
                ?: run {
                    stagingDir.deleteRecursively()
                    throw IOException("Extracted Vosk model is invalid or missing required files (am, conf, graph).")
                }
        } else {
            stagingDir
        }

        if (targetDir.exists()) {
            targetDir.deleteRecursively()
        }
        targetDir.parentFile?.mkdirs()

        val renamed = sourceToPromote.renameTo(targetDir)
        if (!renamed) {
            sourceToPromote.copyRecursively(targetDir, overwrite = true)
        }
        if (stagingDir.exists()) {
            stagingDir.deleteRecursively()
        }
        if (requireKaldiValidation && VoskModelLocator.findValidModelDir(targetDir, maxDepth = 2) == null) {
            targetDir.deleteRecursively()
            throw IOException("Atomic model promotion failed validation at ${targetDir.absolutePath}")
        }
        return entriesCount
    }
}
