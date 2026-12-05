package com.madhumangal.ui.viewmodel

import android.app.Application
import com.madhumangal.util.AppStorageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ModelDownloadTransportTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test(timeout = 15_000)
    fun `getModelsDirectory resolves app-private storage never public Download path`() {
        val app: Application = RuntimeEnvironment.getApplication()
        val modelsDir = AppStorageManager.getModelsDirectory(app, customBasePath = "/storage/emulated/0/Download/custom")
        assertTrue(modelsDir.exists())
        assertFalse(
            "Model storage must never point to public /storage/emulated/0/Download",
            modelsDir.absolutePath.contains("/storage/emulated/0/Download")
        )
        assertTrue(
            "Model storage must live under app-private filesDir or externalFilesDir",
            modelsDir.absolutePath.contains(app.packageName) || modelsDir.absolutePath.startsWith(app.filesDir.absolutePath)
        )
    }

    @Test(timeout = 15_000)
    fun `installZipModelAtomic extracts to staging validates Kaldi and promotes atomically`() {
        val root = tempFolder.newFolder("models_atomic")
        val zipFile = File(root, "vosk_hindi.zip")
        createZip(
            zipFile,
            listOf(
                "vosk-model-small-hi-0.22/am/final.mdl" to "am-bytes",
                "vosk-model-small-hi-0.22/conf/model.conf" to "--mfcc-config=conf/mfcc.conf",
                "vosk-model-small-hi-0.22/graph/HCLG.fst" to "graph-bytes"
            )
        )

        val targetDir = File(root, "vosk_hindi").apply {
            mkdirs()
            File(this, "stale.txt").writeText("old")
        }
        val stagingDir = ModelDownloadTransport.stagingDirFor(root, "vosk_hindi")
        val count = ModelDownloadTransport.installZipModelAtomic(
            zipFile = zipFile,
            stagingDir = stagingDir,
            targetDir = targetDir,
            requireKaldiValidation = true
        )

        assertEquals(3, count)
        assertFalse("Staging dir must be cleaned up after atomic promotion", stagingDir.exists())
        assertFalse("Old stale file must be removed before promotion", File(targetDir, "stale.txt").exists())
        assertTrue(File(targetDir, "am/final.mdl").exists())
        assertTrue(File(targetDir, "conf/model.conf").exists())
        assertTrue(File(targetDir, "graph/HCLG.fst").exists())
    }

    @Test(timeout = 15_000)
    fun `extractZipToDirectory blocks Zip Slip path traversal outside targetDir`() {
        val root = tempFolder.newFolder("zipslip")
        val targetDir = File(root, "extract_target")
        val outsideVictim = File(root, "evil_outside.txt")
        val maliciousZip = File(root, "malicious.zip")
        createZip(
            maliciousZip,
            listOf("../evil_outside.txt" to "pwned")
        )

        var threwSecurity = false
        try {
            ModelDownloadTransport.extractZipToDirectory(maliciousZip, targetDir)
        } catch (_: SecurityException) {
            threwSecurity = true
        }

        assertTrue("Zip Slip entry must throw SecurityException", threwSecurity)
        assertFalse("File must never be written outside targetDir", outsideVictim.exists())
    }

    @Test(timeout = 15_000)
    fun `cleanupStaleDownloadArtifacts deletes part and tmp files cleanly`() {
        val root = tempFolder.newFolder("cleanup_part")
        val part = ModelDownloadTransport.partFileFor(root, "vosk_hindi", isZipArchive = true).apply {
            writeText("partial-corrupt-bytes")
        }
        val tmp = ModelDownloadTransport.stagingDirFor(root, "vosk_hindi").apply {
            mkdirs()
            File(this, "partial.mdl").writeText("x")
        }
        assertTrue(part.exists())
        assertTrue(tmp.exists())

        ModelDownloadTransport.cleanupStaleDownloadArtifacts(root, "vosk_hindi")

        assertFalse(part.exists())
        assertFalse(tmp.exists())
    }

    @Test(timeout = 15_000)
    fun `installZipModelAtomic rejects invalid non-Kaldi archive and removes staging`() {
        val root = tempFolder.newFolder("invalid_kaldi")
        val badZip = File(root, "bad.zip")
        createZip(badZip, listOf("folder/readme.txt" to "not a kaldi model"))
        val stagingDir = ModelDownloadTransport.stagingDirFor(root, "vosk_hindi")
        val targetDir = File(root, "vosk_hindi")

        var failed = false
        try {
            ModelDownloadTransport.installZipModelAtomic(badZip, stagingDir, targetDir, requireKaldiValidation = true)
        } catch (_: IOException) {
            failed = true
        }
        assertTrue(failed)
        assertFalse(stagingDir.exists())
        assertFalse(targetDir.exists())
    }

    private fun createZip(dest: File, entries: List<Pair<String, String>>) {
        ZipOutputStream(dest.outputStream()).use { zos ->
            for ((name, content) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
    }
}
