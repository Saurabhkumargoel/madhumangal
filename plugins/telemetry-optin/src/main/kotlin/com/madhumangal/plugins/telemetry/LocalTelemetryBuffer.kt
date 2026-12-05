package com.madhumangal.plugins.telemetry

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.File

data class TelemetryEventRecord(
    val category: TelemetryCategory,
    val eventType: String,
    val ephemeralId: String,
    val timestampMs: Long,
    val fields: Map<String, String>
)

/**
 * App-private bounded JSONL telemetry ring buffer (`max 200` events) stored under `filesDir/telemetry/`.
 * Supports full inspectable JSON export and 1-tap complete erasure.
 */
class LocalTelemetryBuffer(
    private val telemetryDir: File
) {
    private val lock = Any()
    private val eventsFile = File(telemetryDir, EVENTS_FILE_NAME)
    private val prettyJson = Json { prettyPrint = true }

    fun appendEvent(record: TelemetryEventRecord): Int = synchronized(lock) {
        if (!telemetryDir.exists()) {
            telemetryDir.mkdirs()
        }
        val current = readJsonLinesUnsafe().toMutableList()
        current += serializeRecord(record)
        val bounded = if (current.size > MAX_EVENTS) {
            current.takeLast(MAX_EVENTS)
        } else {
            current
        }
        writeJsonLinesUnsafe(bounded)
        bounded.size
    }

    fun eventCount(): Int = synchronized(lock) {
        readJsonLinesUnsafe().size
    }

    fun readEvents(): List<JsonObject> = synchronized(lock) {
        readJsonLinesUnsafe().mapNotNull { line ->
            runCatching { Json.parseToJsonElement(line).jsonObject }.getOrNull()
        }
    }

    fun exportInspectableJson(
        consent: TelemetryConsentState,
        ephemeralSession: EphemeralSessionId?
    ): String = synchronized(lock) {
        val events = readJsonLinesUnsafe().mapNotNull { line ->
            runCatching { Json.parseToJsonElement(line).jsonObject }.getOrNull()
        }
        val root = buildJsonObject {
            put("schema", SCHEMA_VERSION)
            put("policy", "zero-default-opt-in-local-only")
            putJsonObject("consent") {
                put("crashDiagnosticsEnabled", consent.crashDiagnosticsEnabled)
                put("sttHealthEnabled", consent.sttHealthEnabled)
                put("coarseUxCountsEnabled", consent.coarseUxCountsEnabled)
            }
            if (ephemeralSession != null) {
                putJsonObject("ephemeralSession") {
                    put("id", ephemeralSession.id)
                    put("expiresAtMs", ephemeralSession.expiresAtMs)
                }
            } else {
                put("ephemeralSession", JsonPrimitive(null as String?))
            }
            put("eventCount", events.size)
            put("maxEvents", MAX_EVENTS)
            put("events", JsonArray(events))
        }
        prettyJson.encodeToString(JsonObject.serializer(), root)
    }

    fun eraseAll(): Unit = synchronized(lock) {
        if (eventsFile.exists()) {
            eventsFile.delete()
        }
        telemetryDir.listFiles()?.forEach { file ->
            if (file.isFile) file.delete()
        }
    }

    private fun serializeRecord(record: TelemetryEventRecord): String {
        val scrubbedFields = TelemetryPiiScrubber.sanitizeFields(record.fields)
        val obj = buildJsonObject {
            put("category", record.category.wireName)
            put("eventType", TelemetryPiiScrubber.sanitizeText(record.eventType, 80))
            put("ephemeralId", record.ephemeralId)
            put("timestampMs", record.timestampMs)
            put("fields", buildJsonObject {
                scrubbedFields.toSortedMap().forEach { (k, v) -> put(k, v) }
            })
        }
        return Json.encodeToString(JsonObject.serializer(), obj)
    }

    private fun readJsonLinesUnsafe(): List<String> {
        if (!eventsFile.isFile) return emptyList()
        return runCatching {
            eventsFile.readLines(Charsets.UTF_8).filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun writeJsonLinesUnsafe(lines: List<String>) {
        val content = if (lines.isEmpty()) "" else lines.joinToString("\n", postfix = "\n")
        val tmpFile = File(telemetryDir, "$EVENTS_FILE_NAME.tmp")
        tmpFile.writeText(content, Charsets.UTF_8)
        if (!tmpFile.renameTo(eventsFile)) {
            eventsFile.writeText(content, Charsets.UTF_8)
            tmpFile.delete()
        }
    }

    companion object {
        const val MAX_EVENTS = 200
        const val SCHEMA_VERSION = "madhumangal.telemetry.v1"
        const val EVENTS_FILE_NAME = "events.jsonl"
    }
}
