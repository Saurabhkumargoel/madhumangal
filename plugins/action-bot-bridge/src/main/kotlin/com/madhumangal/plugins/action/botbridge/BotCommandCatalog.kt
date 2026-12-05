package com.madhumangal.plugins.action.botbridge

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class LearnedBotCommand(
    val command: String,
    val aliases: List<String> = emptyList(),
    val args: String = "",
    val description: String = "",
    val voiceHints: List<String> = emptyList(),
    val requiresConfirm: Boolean = false
)

data class BotCommandMatch(
    val command: LearnedBotCommand,
    val formattedDispatchText: String,
    val extractedArgs: String,
    val requiresConfirm: Boolean
)

/** Local persistence store for dynamically learned PC / Telegram bot commands. */
interface BotCommandCatalogStore {
    fun loadCommands(): List<LearnedBotCommand>
    fun saveCommands(commands: List<LearnedBotCommand>)
}

/** File-backed JSON cache storing learned commands inside app-private storage. */
class FileBotCommandCatalogStore(
    private val cacheFile: File
) : BotCommandCatalogStore {

    private val lock = Any()

    override fun loadCommands(): List<LearnedBotCommand> = synchronized(lock) {
        if (!cacheFile.isFile) return emptyList()
        val raw = runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrNull() ?: return emptyList()
        BotCommandCatalog.parseAnyCatalogJson(raw).getOrDefault(emptyList())
    }

    override fun saveCommands(commands: List<LearnedBotCommand>) = synchronized(lock) {
        cacheFile.parentFile?.mkdirs()
        val payload = BotCommandCatalog.serializeToJson(commands)
        cacheFile.writeText(payload, Charsets.UTF_8)
    }
}

/** In-memory store useful for deterministic JVM unit tests. */
class InMemoryBotCommandCatalogStore(
    initial: List<LearnedBotCommand> = emptyList()
) : BotCommandCatalogStore {
    private var commands: List<LearnedBotCommand> = initial
    override fun loadCommands(): List<LearnedBotCommand> = commands
    override fun saveCommands(commands: List<LearnedBotCommand>) {
        this.commands = commands
    }
}

/**
 * Dynamic self-learning command catalog.
 * Parses LAN `GET /v1/commands` JSON and Telegram `getMyCommands` fallback JSON,
 * caches commands locally, and matches spoken utterances without app updates.
 */
object BotCommandCatalog {

    private val DESTRUCTIVE_COMMANDS = setOf("kill", "discard", "promote", "pair_revoke")
    private val SLUG_CLEAN_REGEX = Regex("[^a-z0-9-]+")
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun parseLanRegistryJson(rawJson: String): Result<List<LearnedBotCommand>> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Command catalog JSON is empty" }
        val array = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val root = JSONObject(trimmed)
            if (root.has("commands")) {
                root.getJSONArray("commands")
            } else {
                throw IllegalArgumentException("Missing 'commands' array in LAN catalog JSON")
            }
        }
        parseCommandArray(array, isTelegramFallback = false)
    }

    fun parseTelegramGetMyCommandsJson(rawJson: String): Result<List<LearnedBotCommand>> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Telegram getMyCommands JSON is empty" }
        val array = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val root = JSONObject(trimmed)
            if (root.has("result")) {
                root.getJSONArray("result")
            } else {
                throw IllegalArgumentException("Missing 'result' array in Telegram getMyCommands JSON")
            }
        }
        parseCommandArray(array, isTelegramFallback = true)
    }

    fun parseAnyCatalogJson(rawJson: String): Result<List<LearnedBotCommand>> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Catalog JSON is empty"))
        if (trimmed.startsWith("{")) {
            val root = runCatching { JSONObject(trimmed) }.getOrElse { return Result.failure(it) }
            if (root.has("commands")) return parseLanRegistryJson(trimmed)
            if (root.has("result")) return parseTelegramGetMyCommandsJson(trimmed)
        }
        return parseLanRegistryJson(trimmed)
    }

    fun serializeToJson(commands: List<LearnedBotCommand>): String {
        val arr = JSONArray()
        for (cmd in commands) {
            arr.put(
                JSONObject().apply {
                    put("command", cmd.command)
                    put("aliases", JSONArray(cmd.aliases))
                    put("args", cmd.args)
                    put("description", cmd.description)
                    put("voice_hints", JSONArray(cmd.voiceHints))
                    put("requires_confirm", cmd.requiresConfirm)
                }
            )
        }
        return JSONObject().put("commands", arr).toString(2)
    }

    fun matchVoiceUtterance(
        utterance: String,
        commands: List<LearnedBotCommand>
    ): BotCommandMatch? {
        val rawTrimmed = utterance.trim()
        if (rawTrimmed.isEmpty() || commands.isEmpty()) return null
        val normalized = normalizePhrase(rawTrimmed)

        if (rawTrimmed.startsWith("/")) {
            val slashTokens = rawTrimmed.removePrefix("/").split(WHITESPACE_REGEX, limit = 2)
            val cmdToken = slashTokens.firstOrNull()?.lowercase(Locale.ROOT)?.substringBefore("@").orEmpty()
            val args = slashTokens.getOrNull(1)?.trim().orEmpty()
            val cmdMatch = commands.firstOrNull {
                it.command == cmdToken || cmdToken in it.aliases
            }
            if (cmdMatch != null) {
                return buildMatch(cmdMatch, args)
            }
        }

        var bestMatch: Pair<Int, BotCommandMatch>? = null
        for (cmd in commands) {
            val triggers = buildTriggerPhrases(cmd)
            for (trigger in triggers) {
                val cleanTrigger = normalizePhrase(trigger)
                if (cleanTrigger.isEmpty()) continue
                val matchResult = findTriggerWithOptionalTrailingArgs(normalized, rawTrimmed, cleanTrigger, cmd)
                if (matchResult != null) {
                    val score = cleanTrigger.length + if (normalized == cleanTrigger) 100 else 0
                    if (bestMatch == null || score > bestMatch.first) {
                        bestMatch = score to matchResult
                    }
                }
            }
        }
        return bestMatch?.second
    }

    private fun buildTriggerPhrases(cmd: LearnedBotCommand): List<String> {
        val phrases = LinkedHashSet<String>()
        phrases.addAll(cmd.voiceHints)
        phrases.add(cmd.command.replace('_', ' '))
        phrases.addAll(cmd.aliases.map { it.replace('_', ' ') })
        return phrases.toList()
    }

    private fun findTriggerWithOptionalTrailingArgs(
        normalizedUtterance: String,
        rawUtterance: String,
        cleanTrigger: String,
        cmd: LearnedBotCommand
    ): BotCommandMatch? {
        if (normalizedUtterance == cleanTrigger) {
            return buildMatch(cmd, "")
        }
        if (normalizedUtterance.startsWith("$cleanTrigger ")) {
            val trailing = rawUtterance.trim()
                .dropPrefixCaseInsensitive(cleanTrigger)
                .trim()
            return buildMatch(cmd, trailing)
        }
        val boundaryRegex = Regex("(?:^|\\s)${Regex.escape(cleanTrigger)}(?=$|\\s)")
        val found = boundaryRegex.find(normalizedUtterance) ?: return null
        val afterIdx = found.range.last + 1
        val trailing = normalizedUtterance.substring(afterIdx).trim()
        return buildMatch(cmd, if (cmd.args.isNotBlank()) trailing else "")
    }

    private fun buildMatch(cmd: LearnedBotCommand, rawArgs: String): BotCommandMatch {
        val cleanArgs = rawArgs.trim()
        val dispatchText = when {
            cmd.command in setOf("new", "idea") && cleanArgs.isNotBlank() -> {
                val slug = slugifyIdea(cleanArgs)
                "/${cmd.command} $slug $cleanArgs"
            }
            cleanArgs.isNotBlank() && cmd.args.isNotBlank() -> "/${cmd.command} $cleanArgs"
            else -> "/${cmd.command}"
        }
        return BotCommandMatch(
            command = cmd,
            formattedDispatchText = dispatchText,
            extractedArgs = cleanArgs,
            requiresConfirm = cmd.requiresConfirm || cmd.command in DESTRUCTIVE_COMMANDS
        )
    }

    private fun parseCommandArray(array: JSONArray, isTelegramFallback: Boolean): List<LearnedBotCommand> {
        val out = mutableListOf<LearnedBotCommand>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val cmdName = obj.optString("command", "")
                .trim()
                .removePrefix("/")
                .lowercase(Locale.ROOT)
            if (cmdName.isBlank()) continue

            val aliases = readStringArray(obj.optJSONArray("aliases"))
                .map { it.trim().removePrefix("/").lowercase(Locale.ROOT) }
                .filter { it.isNotBlank() }
            val args = obj.optString("args", "").trim()
            val description = obj.optString("description", "").trim()
            val hintsKey = if (obj.has("voice_hints")) "voice_hints" else "voiceHints"
            val explicitHints = readStringArray(obj.optJSONArray(hintsKey))
                .map { it.trim() }
                .filter { it.isNotBlank() }
            val hints = if (explicitHints.isNotEmpty() || !isTelegramFallback) {
                explicitHints
            } else {
                listOf(cmdName.replace('_', ' '))
            }
            val requiresConfirm = obj.optBoolean(
                "requires_confirm",
                obj.optBoolean("requiresConfirm", false)
            ) || cmdName in DESTRUCTIVE_COMMANDS

            out += LearnedBotCommand(
                command = cmdName,
                aliases = aliases,
                args = args,
                description = description,
                voiceHints = hints,
                requiresConfirm = requiresConfirm
            )
        }
        return out.distinctBy { it.command }
    }

    private fun readStringArray(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return List(arr.length()) { idx -> arr.optString(idx, "") }
    }

    private fun normalizePhrase(input: String): String =
        input.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\s/_-]"), " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()

    private fun String.dropPrefixCaseInsensitive(prefix: String): String {
        val tokens = prefix.split(' ').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return this
        val pattern = tokens.joinToString("\\s+") { Regex.escape(it) }
        val regex = Regex("^\\s*$pattern\\b", RegexOption.IGNORE_CASE)
        return this.replaceFirst(regex, "")
    }

    fun slugifyIdea(raw: String): String {
        val base = raw.trim()
            .lowercase(Locale.ROOT)
            .split(WHITESPACE_REGEX)
            .take(4)
            .joinToString("-")
        return SLUG_CLEAN_REGEX.replace(base, "-").trim('-').take(40).ifBlank { "voice-idea" }
    }
}
