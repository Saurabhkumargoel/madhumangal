package com.madhumangal.plugins.stt.vosk

import java.io.File

/**
 * Discovers and validates offline Kaldi/Vosk model directories using strict
 * conjunction validation (`am && conf && graph`) and bounded recursive search.
 */
object VoskModelLocator {

    val PREFERRED_MODEL_DIRS = listOf(
        "vosk_hindi",
        "vosk_en_in",
        "vosk_hindi_large"
    )

    private const val DEFAULT_MAX_DEPTH = 2

    /**
     * Validates that [dir] contains all required Kaldi model components (`am`, `conf`, and `graph`).
     */
    fun isValidModelFolder(dir: File?): Boolean {
        if (dir == null || !dir.exists() || !dir.isDirectory) return false

        val am = File(dir, "am")
        val conf = File(dir, "conf")
        val graph = File(dir, "graph")

        val hasAm = (am.isDirectory && !am.listFiles().isNullOrEmpty()) ||
            File(dir, "final.mdl").exists() ||
            File(dir, "model").exists()

        val hasConf = (conf.isDirectory &&
            (File(conf, "model.conf").exists() || File(conf, "mfcc.conf").exists())) ||
            File(dir, "model.conf").exists() ||
            File(dir, "mfcc.conf").exists()

        val hasGraph = (graph.isDirectory && !graph.listFiles().isNullOrEmpty()) ||
            File(dir, "HCLG.fst").exists() ||
            File(dir, "HCLr.fst").exists() ||
            File(dir, "Gr.fst").exists()

        return hasAm && hasConf && hasGraph
    }

    /**
     * Recursively locates a valid Kaldi model directory starting at [baseDir],
     * handling nested archive extraction layouts up to [maxDepth] levels deep.
     */
    fun findValidModelDir(baseDir: File?, maxDepth: Int = DEFAULT_MAX_DEPTH): File? {
        if (baseDir == null || !baseDir.exists() || !baseDir.isDirectory) return null
        return searchRecursive(baseDir, depth = 0, maxDepth = maxDepth.coerceAtLeast(0))
    }

    private fun searchRecursive(dir: File, depth: Int, maxDepth: Int): File? {
        if (isValidModelFolder(dir)) return dir
        if (depth >= maxDepth) return null

        val subdirs = dir.listFiles()
            ?.filter { it.isDirectory }
            ?.sortedBy { it.name }
            ?: return null

        for (sub in subdirs) {
            val match = searchRecursive(sub, depth + 1, maxDepth)
            if (match != null) return match
        }
        return null
    }

    /**
     * Resolves the highest-priority valid model directory inside [modelsRootPath].
     */
    fun resolvePreferredModelDir(
        modelsRootPath: String,
        preferredSubdirs: List<String> = PREFERRED_MODEL_DIRS
    ): File? {
        if (modelsRootPath.isBlank()) return null
        val rootDir = File(modelsRootPath)
        if (!rootDir.exists() || !rootDir.isDirectory) return null

        for (subdirName in preferredSubdirs) {
            val candidate = File(rootDir, subdirName)
            findValidModelDir(candidate)?.let { return it }
        }
        return findValidModelDir(rootDir)
    }

    /**
     * Resolves a valid Kaldi model directory tailored to the user's selected STT identifier.
     */
    fun resolveModelDirForSelection(modelsRootPath: String, selectedSttId: String): File? {
        val orderedCandidates = when (selectedSttId) {
            "vosk_en_in" -> listOf("vosk_en_in", "vosk_hindi", "vosk_hindi_large")
            "vosk_hindi_large" -> listOf("vosk_hindi_large", "vosk_hindi", "vosk_en_in")
            else -> PREFERRED_MODEL_DIRS
        }
        return resolvePreferredModelDir(modelsRootPath, orderedCandidates)
    }
}
