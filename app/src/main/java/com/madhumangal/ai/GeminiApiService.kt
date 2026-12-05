package com.madhumangal.ai

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object GeminiApiService {

    const val DEFAULT_FAST_MODEL = "gemini-3.5-flash-lite"
    const val DEFAULT_SYNTHESIS_MODEL = "gemini-3.8-flash"

    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"

    /**
     * Normalizes retired Gemini model identifiers to the active fast model baseline.
     */
    fun normalizeModelName(model: String?): String {
        val trimmed = model?.trim().orEmpty()
        if (trimmed.isBlank()) return DEFAULT_FAST_MODEL
        if (trimmed.startsWith("gemini-1.") || trimmed.startsWith("gemini-2.")) {
            return DEFAULT_FAST_MODEL
        }
        return trimmed
    }

    /**
     * Transcribes an audio file (WAV) directly using Google Gemini multimodal audio API.
     * Supports Hindi, Hinglish, and English with high verbatim accuracy.
     */
    suspend fun transcribeAudioWithGemini(
        audioFile: File,
        apiKey: String,
        model: String = DEFAULT_FAST_MODEL
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!audioFile.exists() || audioFile.length() <= 44) {
            return@withContext Result.failure(IllegalArgumentException("Audio file is empty or missing"))
        }
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Gemini API key is missing"))
        }

        val audioBytes = audioFile.readBytes()
        val base64Audio = Base64.encodeToString(audioBytes, Base64.NO_WRAP)

        val requestBody = JSONObject().apply {
            val parts = JSONArray().apply {
                put(JSONObject().apply {
                    put("inline_data", JSONObject().apply {
                        put("mime_type", "audio/wav")
                        put("data", base64Audio)
                    })
                })
                put(JSONObject().apply {
                    put(
                        "text",
                        "Transcribe this audio recording verbatim. It contains speech in Hindi, Hinglish, or English. Return ONLY the transcribed words with correct punctuation, with no intro, outro, or quotes."
                    )
                })
            }
            put("contents", JSONArray().put(JSONObject().put("parts", parts)))
        }

        executeGenerateContent(
            model = model,
            apiKey = apiKey,
            requestBody = requestBody,
            connectTimeoutMs = 20_000,
            readTimeoutMs = 25_000
        )
    }

    /**
     * Extracts structured todos and notes from transcript using Gemini API.
     */
    suspend fun extractTasksWithGemini(
        transcript: String,
        apiKey: String,
        model: String = DEFAULT_FAST_MODEL
    ): Result<List<TinyAiProcessor.ExtractedTask>> = withContext(Dispatchers.IO) {
        if (transcript.isBlank() || apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Empty transcript or API key"))
        }

        val prompt = """
            Analyze this transcribed audio text (in Hindi, Hinglish, or English):
            "$transcript"

            Extract action items, todos, tasks, or notes.
            For each item, output one line formatted EXACTLY as:
            TASK||[Group]||[Priority]||[IsQuickWin]||[Title]||[Description]

            Where:
            [Group] is one of: Work, Shopping, Personal, Urgent, Ideas
            [Priority] is one of: 1 (LOW), 2 (MEDIUM), 3 (HIGH)
            [IsQuickWin] is: true or false
            [Title] is: short action title
            [Description] is: brief explanation

            Example:
            TASK||Personal||3||true||Call Mother||Call mother today at 5pm
        """.trimIndent()

        val requestBody = JSONObject().apply {
            val parts = JSONArray().put(JSONObject().put("text", prompt))
            put("contents", JSONArray().put(JSONObject().put("parts", parts)))
        }

        executeGenerateContent(
            model = model,
            apiKey = apiKey,
            requestBody = requestBody,
            connectTimeoutMs = 15_000,
            readTimeoutMs = 20_000
        ).map { text ->
            val tasks = mutableListOf<TinyAiProcessor.ExtractedTask>()
            text.lines().forEach { line ->
                if (line.startsWith("TASK||")) {
                    val parts = line.split("||")
                    if (parts.size >= 6) {
                        tasks.add(
                            TinyAiProcessor.ExtractedTask(
                                title = parts[4].trim(),
                                description = parts[5].trim(),
                                group = parts[1].trim(),
                                priority = parts[2].trim().toIntOrNull() ?: 2,
                                isLowHangingFruit = parts[3].trim().toBoolean()
                            )
                        )
                    }
                }
            }
            tasks
        }
    }

    /**
     * Interactive conversational AI response using Gemini Flash models.
     * Yields concise, dynamic assistant responses for voice TTS and chat.
     */
    suspend fun chatWithGemini(
        query: String,
        apiKey: String,
        model: String = DEFAULT_FAST_MODEL,
        systemInstruction: String = "You are a warm, intelligent, concise voice assistant in Madhumangal. Give natural, helpful answers in the user's language (Hindi, Hinglish, or English). Keep voice responses direct and easy to listen to.",
        contextInfo: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        if (query.isBlank() || apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Empty query or API key"))
        }

        val fullPrompt = if (!contextInfo.isNullOrBlank()) {
            "Context information:\n$contextInfo\n\nUser Question:\n$query"
        } else {
            query
        }

        val requestBody = JSONObject().apply {
            val parts = JSONArray().put(JSONObject().put("text", fullPrompt))
            put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            if (systemInstruction.isNotBlank()) {
                val sysParts = JSONArray().put(JSONObject().put("text", systemInstruction))
                put("systemInstruction", JSONObject().put("parts", sysParts))
            }
        }

        executeGenerateContent(
            model = model,
            apiKey = apiKey,
            requestBody = requestBody,
            connectTimeoutMs = 15_000,
            readTimeoutMs = 20_000
        )
    }

    /**
     * Shared HTTP transport for Gemini generateContent endpoints.
     * Passes credentials strictly via the `x-goog-api-key` header (never URL query params).
     */
    suspend fun executeGenerateContent(
        model: String,
        apiKey: String,
        requestBody: JSONObject,
        connectTimeoutMs: Int = 15_000,
        readTimeoutMs: Int = 20_000
    ): Result<String> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val resolvedModel = normalizeModelName(model)
            val endpoint = "$BASE_URL/$resolvedModel:generateContent"
            val url = URL(endpoint)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-goog-api-key", apiKey.trim())
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                doOutput = true
            }

            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(requestBody.toString())
                writer.flush()
            }

            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK) {
                val responseStr = BufferedReader(
                    InputStreamReader(connection.inputStream, Charsets.UTF_8)
                ).use { it.readText() }
                val jsonResponse = JSONObject(responseStr)
                val candidates = jsonResponse.optJSONArray("candidates")
                val text = candidates
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    ?.trim()
                    .orEmpty()
                if (text.isNotBlank()) {
                    Result.success(text)
                } else {
                    Result.failure(Exception("Empty response returned by Gemini API"))
                }
            } else {
                val errorStream = connection.errorStream
                val errorMsg = if (errorStream != null) {
                    BufferedReader(InputStreamReader(errorStream, Charsets.UTF_8)).use { it.readText() }
                } else {
                    "HTTP $responseCode"
                }
                Result.failure(Exception("Gemini API Error ($responseCode): $errorMsg"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }
}
