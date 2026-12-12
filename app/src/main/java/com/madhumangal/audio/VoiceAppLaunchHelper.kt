package com.madhumangal.audio

import android.content.Context
import android.content.Intent
import com.madhumangal.MainActivity
import com.madhumangal.assist.ExternalAssistantTriggerCoordinator
import java.util.Locale

internal sealed class AppLaunchTarget {
    data object Self : AppLaunchTarget()
    data class NamedApp(val appName: String) : AppLaunchTarget()
}

/**
 * Parses and executes voice "open app" / "open <name>" commands.
 * Defaults to opening Madhumangal itself unless another app is explicitly named.
 */
internal object VoiceAppLaunchHelper {

    private val SELF_APP_ALIASES = setOf(
        "app", "the app", "this app", "madhumangal", "madhu", "assistant", "ऐप", "मधुमंगल"
    )

    fun parseAppLaunchTarget(query: String, customBotName: String): AppLaunchTarget? {
        val trimmed = query.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        val rawTarget = when {
            lower == "open" || lower == "open app" || lower == "launch app" -> "app"
            lower.startsWith("open ") -> trimmed.substring(5).trim()
            lower.startsWith("launch ") -> trimmed.substring(7).trim()
            lower.endsWith(" खोलो") -> trimmed.removeSuffix(" खोलो").trim()
            else -> return null
        }.trim('.', '!', '?', ',', ' ')

        if (rawTarget.isBlank()) return AppLaunchTarget.Self
        val targetLower = rawTarget.lowercase(Locale.ROOT)
        val botLower = customBotName.trim().lowercase(Locale.ROOT)
        return if (targetLower in SELF_APP_ALIASES || (botLower.isNotBlank() && targetLower == botLower)) {
            AppLaunchTarget.Self
        } else {
            AppLaunchTarget.NamedApp(rawTarget)
        }
    }

    fun executeAppLaunch(context: Context, target: AppLaunchTarget, isHindi: Boolean): String = when (target) {
        AppLaunchTarget.Self -> {
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            runCatching { context.startActivity(intent) }
            if (isHindi) "मधुमंगल खोल रहा हूँ।" else "Opening Madhumangal."
        }
        is AppLaunchTarget.NamedApp -> {
            val pm = context.packageManager
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = runCatching { pm.queryIntentActivities(launcherIntent, 0) }.getOrDefault(emptyList())
            val needle = target.appName.lowercase(Locale.ROOT)
            val match = resolved.firstOrNull { info ->
                info.activityInfo.packageName != context.packageName &&
                    info.loadLabel(pm).toString().lowercase(Locale.ROOT) == needle
            } ?: resolved.firstOrNull { info ->
                info.activityInfo.packageName != context.packageName &&
                    info.loadLabel(pm).toString().lowercase(Locale.ROOT).contains(needle)
            }
            val launchIntent = match?.activityInfo?.packageName?.let { pkg ->
                pm.getLaunchIntentForPackage(pkg)?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            }
            if (launchIntent != null) {
                val pkg = match.activityInfo.packageName
                val label = match.loadLabel(pm).toString()
                ExternalAssistantTriggerCoordinator.bindApplicationContext(context.applicationContext)
                ExternalAssistantTriggerCoordinator.shared.triggerExternalPackageLaunch(pkg, label) {
                    runCatching {
                        context.startActivity(launchIntent)
                        true
                    }.getOrDefault(false)
                }
                if (isHindi) "$label खोल रहा हूँ।" else "Opening $label."
            } else {
                if (isHindi) "${target.appName} ऐप नहीं मिला।" else "Couldn't find ${target.appName} installed."
            }
        }
    }
}
