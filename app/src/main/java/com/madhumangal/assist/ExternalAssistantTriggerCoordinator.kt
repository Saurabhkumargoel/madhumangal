package com.madhumangal.assist

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicReference

sealed class ExternalTriggerTarget {
    abstract val displayName: String

    sealed class Tier1Intent : ExternalTriggerTarget() {
        data class Assist(
            val targetPackage: String? = null,
            val queryText: String? = null,
            override val displayName: String = "System Assistant"
        ) : Tier1Intent()

        data class VoiceCommand(
            val targetPackage: String? = null,
            override val displayName: String = "Voice Assistant"
        ) : Tier1Intent()

        data class SendImage(
            val imageUriString: String,
            val targetPackage: String? = null,
            val extraText: String? = null,
            override val displayName: String = "Share Screen Image"
        ) : Tier1Intent()
    }

    data class Tier2ExportedSlot(
        val slotIndex: Int,
        val packageName: String,
        val activityClassName: String,
        val intentAction: String? = null,
        override val displayName: String = activityClassName.substringAfterLast('.')
    ) : ExternalTriggerTarget()

    sealed class Tier3Shizuku : ExternalTriggerTarget() {
        data class ClickStatusBarTile(
            val tileComponent: String,
            override val displayName: String = "Quick Tile"
        ) : Tier3Shizuku()

        data class AmStartComponent(
            val activityComponent: String,
            override val displayName: String = "Shizuku Activity"
        ) : Tier3Shizuku()
    }
}

interface AssistantVisibilityHost {
    fun hideSelf()
    fun showSelfIfAllowed() {}
}

interface ExternalTargetLauncher {
    fun launchTier1(target: ExternalTriggerTarget.Tier1Intent): Boolean
    fun launchTier2(target: ExternalTriggerTarget.Tier2ExportedSlot): Boolean
    fun launchTier3Shizuku(argv: List<String>): Boolean
}

data class ExternalTriggerResult(
    val success: Boolean,
    val tier: Int,
    val selfHidden: Boolean,
    val message: String
)

/**
 * Coordinates multi-assistant and external app triggering across Tier 1 (ASSIST/VOICE_COMMAND/SEND),
 * Tier 2 (custom exported Activity slots), and Tier 3 (Shizuku click-tile / am start -n).
 * Strictly invokes hideSelf() BEFORE launching the target and keeps self hidden until
 * the triggered app closes or the user re-invokes the assistant.
 */
class ExternalAssistantTriggerCoordinator(
    private val visibilityHost: AssistantVisibilityHost,
    private val launcher: ExternalTargetLauncher
) {
    private val _isSelfHidden = MutableStateFlow(false)
    val isSelfHidden: StateFlow<Boolean> = _isSelfHidden.asStateFlow()

    @Volatile
    var activeExternalTarget: String? = null
        private set

    fun isSelfHiddenNow(): Boolean = _isSelfHidden.value

    fun canShowAssistantOverlay(): Boolean = !_isSelfHidden.value

    fun trigger(target: ExternalTriggerTarget): ExternalTriggerResult {
        return when (target) {
            is ExternalTriggerTarget.Tier1Intent -> triggerTier1(target)
            is ExternalTriggerTarget.Tier2ExportedSlot -> triggerTier2(target)
            is ExternalTriggerTarget.Tier3Shizuku -> triggerTier3(target)
        }
    }

    fun triggerExternalPackageLaunch(
        packageName: String,
        displayName: String = packageName,
        launchBlock: () -> Boolean
    ): ExternalTriggerResult {
        val validPkg = validatePackageName(packageName).getOrElse { err ->
            return ExternalTriggerResult(false, tier = 1, selfHidden = _isSelfHidden.value, message = err.message ?: "Invalid package")
        }
        hideBeforeLaunch(validPkg)
        val launched = runCatching { launchBlock() }.getOrDefault(false)
        return finalizeLaunch(launched, tier = 1, displayName = displayName)
    }

    fun onTriggeredAppClosed() {
        if (!_isSelfHidden.value && activeExternalTarget == null) return
        _isSelfHidden.value = false
        activeExternalTarget = null
        runCatching { visibilityHost.showSelfIfAllowed() }
    }

    fun onUserReinvokedAssistant() {
        if (!_isSelfHidden.value && activeExternalTarget == null) return
        _isSelfHidden.value = false
        activeExternalTarget = null
        runCatching { visibilityHost.showSelfIfAllowed() }
    }

    private fun triggerTier1(target: ExternalTriggerTarget.Tier1Intent): ExternalTriggerResult {
        val targetPkg = when (target) {
            is ExternalTriggerTarget.Tier1Intent.Assist -> target.targetPackage
            is ExternalTriggerTarget.Tier1Intent.VoiceCommand -> target.targetPackage
            is ExternalTriggerTarget.Tier1Intent.SendImage -> target.targetPackage
        }
        if (targetPkg != null) {
            validatePackageName(targetPkg).getOrElse { err ->
                return ExternalTriggerResult(false, tier = 1, selfHidden = _isSelfHidden.value, message = err.message ?: "Invalid target package")
            }
        }
        if (target is ExternalTriggerTarget.Tier1Intent.SendImage && target.imageUriString.isBlank()) {
            return ExternalTriggerResult(false, tier = 1, selfHidden = _isSelfHidden.value, message = "Image URI cannot be blank")
        }
        hideBeforeLaunch(targetPkg ?: target.displayName)
        val launched = runCatching { launcher.launchTier1(target) }.getOrDefault(false)
        return finalizeLaunch(launched, tier = 1, displayName = target.displayName)
    }

    private fun triggerTier2(target: ExternalTriggerTarget.Tier2ExportedSlot): ExternalTriggerResult {
        val pkg = validatePackageName(target.packageName).getOrElse { err ->
            return ExternalTriggerResult(false, tier = 2, selfHidden = _isSelfHidden.value, message = err.message ?: "Invalid slot package")
        }
        val cls = validateClassName(target.activityClassName).getOrElse { err ->
            return ExternalTriggerResult(false, tier = 2, selfHidden = _isSelfHidden.value, message = err.message ?: "Invalid slot class")
        }
        val validated = target.copy(packageName = pkg, activityClassName = cls)
        hideBeforeLaunch("$pkg/$cls")
        val launched = runCatching { launcher.launchTier2(validated) }.getOrDefault(false)
        return finalizeLaunch(launched, tier = 2, displayName = target.displayName)
    }

    private fun triggerTier3(target: ExternalTriggerTarget.Tier3Shizuku): ExternalTriggerResult {
        val argv = buildTier3Argv(target).getOrElse { err ->
            return ExternalTriggerResult(false, tier = 3, selfHidden = _isSelfHidden.value, message = err.message ?: "Rejected Shizuku command")
        }
        hideBeforeLaunch(argv.last())
        val launched = runCatching { launcher.launchTier3Shizuku(argv) }.getOrDefault(false)
        return finalizeLaunch(launched, tier = 3, displayName = target.displayName)
    }

    private fun hideBeforeLaunch(targetLabel: String) {
        _isSelfHidden.value = true
        activeExternalTarget = targetLabel
        visibilityHost.hideSelf()
    }

    private fun finalizeLaunch(launched: Boolean, tier: Int, displayName: String): ExternalTriggerResult {
        return if (launched) {
            ExternalTriggerResult(
                success = true,
                tier = tier,
                selfHidden = true,
                message = "Triggered $displayName"
            )
        } else {
            _isSelfHidden.value = false
            activeExternalTarget = null
            runCatching { visibilityHost.showSelfIfAllowed() }
            ExternalTriggerResult(
                success = false,
                tier = tier,
                selfHidden = false,
                message = "Unable to launch $displayName"
            )
        }
    }

    companion object {
        private val SHELL_META_REGEX = Regex("[;|&`$()<>\\\\\"'\\s\\r\\n]")
        private val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
        private val CLASS_REGEX = Regex("^\\.?[a-zA-Z0-9_$.]+$")
        private val COMPONENT_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+/\\.?[a-zA-Z0-9_$.]+$")

        private val appContextRef = AtomicReference<Context?>(null)

        val shared: ExternalAssistantTriggerCoordinator by lazy {
            ExternalAssistantTriggerCoordinator(
                visibilityHost = AndroidAssistantVisibilityHost(appContextRef),
                launcher = AndroidExternalTargetLauncher(appContextRef)
            )
        }

        fun bindApplicationContext(context: Context) {
            appContextRef.compareAndSet(null, context.applicationContext)
        }

        fun validatePackageName(raw: String): Result<String> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.length > 128) {
                return Result.failure(IllegalArgumentException("Package name is blank or too long"))
            }
            if (SHELL_META_REGEX.containsMatchIn(trimmed)) {
                return Result.failure(SecurityException("Rejected shell metacharacters in package name"))
            }
            if (!PACKAGE_REGEX.matches(trimmed)) {
                return Result.failure(IllegalArgumentException("Invalid Android package identifier: $trimmed"))
            }
            return Result.success(trimmed)
        }

        fun validateClassName(raw: String): Result<String> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.length > 192) {
                return Result.failure(IllegalArgumentException("Activity class name is blank or too long"))
            }
            if (SHELL_META_REGEX.containsMatchIn(trimmed)) {
                return Result.failure(SecurityException("Rejected shell metacharacters in class name"))
            }
            if (!CLASS_REGEX.matches(trimmed)) {
                return Result.failure(IllegalArgumentException("Invalid Android class name: $trimmed"))
            }
            return Result.success(trimmed)
        }

        fun validateComponentName(raw: String): Result<String> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.length > 256) {
                return Result.failure(IllegalArgumentException("Component name is blank or too long"))
            }
            if (SHELL_META_REGEX.containsMatchIn(trimmed)) {
                return Result.failure(SecurityException("Rejected shell metacharacters in component: $trimmed"))
            }
            if (!COMPONENT_REGEX.matches(trimmed)) {
                return Result.failure(IllegalArgumentException("Invalid Android component: $trimmed"))
            }
            return Result.success(trimmed)
        }

        fun buildTier3Argv(target: ExternalTriggerTarget.Tier3Shizuku): Result<List<String>> = when (target) {
            is ExternalTriggerTarget.Tier3Shizuku.ClickStatusBarTile -> {
                val comp = validateComponentName(target.tileComponent).getOrElse { return Result.failure(it) }
                Result.success(listOf("cmd", "statusbar", "click-tile", comp))
            }
            is ExternalTriggerTarget.Tier3Shizuku.AmStartComponent -> {
                val comp = validateComponentName(target.activityComponent).getOrElse { return Result.failure(it) }
                Result.success(listOf("am", "start", "-n", comp))
            }
        }
    }
}

private class AndroidAssistantVisibilityHost(
    private val contextRef: AtomicReference<Context?>
) : AssistantVisibilityHost {
    override fun hideSelf() {
        val ctx = contextRef.get()
        if (ctx != null) {
            ScreenScanOverlayService.dismissOverlay(ctx)
        }
        FloatingAssistBubbleService.setHiddenForExternalApp(true)
        MadhumangalVoiceInteractionSession.hideActiveSessionForExternalApp()
    }

    override fun showSelfIfAllowed() {
        FloatingAssistBubbleService.setHiddenForExternalApp(false)
    }
}

private class AndroidExternalTargetLauncher(
    private val contextRef: AtomicReference<Context?>
) : ExternalTargetLauncher {

    override fun launchTier1(target: ExternalTriggerTarget.Tier1Intent): Boolean {
        val ctx = contextRef.get() ?: return false
        val intent = when (target) {
            is ExternalTriggerTarget.Tier1Intent.Assist -> Intent(Intent.ACTION_ASSIST).apply {
                target.targetPackage?.let { setPackage(it) }
                target.queryText?.takeIf { it.isNotBlank() }?.let { putExtra(Intent.EXTRA_TEXT, it) }
            }
            is ExternalTriggerTarget.Tier1Intent.VoiceCommand -> Intent(Intent.ACTION_VOICE_COMMAND).apply {
                target.targetPackage?.let { setPackage(it) }
            }
            is ExternalTriggerTarget.Tier1Intent.SendImage -> Intent(Intent.ACTION_SEND).apply {
                type = "image/*"
                putExtra(Intent.EXTRA_STREAM, Uri.parse(target.imageUriString))
                target.extraText?.takeIf { it.isNotBlank() }?.let { putExtra(Intent.EXTRA_TEXT, it) }
                target.targetPackage?.let { setPackage(it) }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val targetComponent = resolveNonSelfComponent(ctx, intent, hasExplicitPackage = when (target) {
            is ExternalTriggerTarget.Tier1Intent.Assist -> target.targetPackage != null
            is ExternalTriggerTarget.Tier1Intent.VoiceCommand -> target.targetPackage != null
            is ExternalTriggerTarget.Tier1Intent.SendImage -> target.targetPackage != null
        }) ?: return false
        intent.component = targetComponent
        return runCatching {
            ctx.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun resolveNonSelfComponent(
        ctx: Context,
        intent: Intent,
        hasExplicitPackage: Boolean
    ): ComponentName? {
        val pm = ctx.packageManager
        if (hasExplicitPackage) {
            return intent.resolveActivity(pm)
        }
        val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
        val external = resolved.firstOrNull { it.activityInfo?.packageName != ctx.packageName }
        if (external != null) {
            return ComponentName(external.activityInfo.packageName, external.activityInfo.name)
        }
        val fallback = intent.resolveActivity(pm) ?: return null
        return fallback.takeIf { it.packageName != ctx.packageName }
    }

    override fun launchTier2(target: ExternalTriggerTarget.Tier2ExportedSlot): Boolean {
        val ctx = contextRef.get() ?: return false
        val resolvedClass = if (target.activityClassName.startsWith(".")) {
            target.packageName + target.activityClassName
        } else {
            target.activityClassName
        }
        val intent = Intent().apply {
            target.intentAction?.takeIf { it.isNotBlank() }?.let { action = it }
            component = ComponentName(target.packageName, resolvedClass)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (intent.resolveActivity(ctx.packageManager) == null) return false
        return runCatching {
            ctx.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    override fun launchTier3Shizuku(argv: List<String>): Boolean {
        val ctx = contextRef.get() ?: return false
        var executed = false
        val outcome = ShizukuAvailabilityResolver.handleOnDemand(ctx) {
            executed = ShizukuReflectionBridge.executeAllowlistedCommandBytes(argv).success
        }
        return outcome == ShizukuOnDemandActionOutcome.EXECUTED && executed
    }
}
