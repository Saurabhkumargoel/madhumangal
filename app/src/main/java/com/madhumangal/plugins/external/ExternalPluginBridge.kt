package com.madhumangal.plugins.external

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import dev.madhu.contract.CallerAuthSpec
import dev.madhu.contract.EcosystemPackages
import dev.madhu.contract.ScreenQrContract
import dev.madhu.contract.VoiceEngineContract

/** Routing decision for screen / image QR scanning across external `madhu-qr` vs built-in ZXing. */
sealed interface ScreenQrRoute {
    data class DelegateToExternalMadhuQr(
        val plugin: DiscoveredEcosystemPlugin,
        val intentSpec: ScreenQrContract.QrIntentSpec,
    ) : ScreenQrRoute

    data class FallbackToBuiltInZxing(
        val reason: String,
    ) : ScreenQrRoute
}

/** Built-in STT fallback backend used when external `madhu-stt` is absent or unavailable. */
enum class BuiltInSttFallback {
    VOSK_OFFLINE,
    ANDROID_SPEECH_RECOGNIZER,
    UNAVAILABLE,
}

/** Routing decision for voice STT across external `madhu-stt` vs built-in Vosk/Android STT. */
sealed interface VoiceEngineRoute {
    val suppressLocalVoicePrompt: Boolean

    data class ExternalMadhuStt(
        val plugin: DiscoveredEcosystemPlugin,
        val orderedTiers: List<VoiceEngineContract.VoiceEngineTier>,
        val fallbackBackend: BuiltInSttFallback,
        override val suppressLocalVoicePrompt: Boolean = true,
    ) : VoiceEngineRoute

    data class BuiltInStt(
        val backend: BuiltInSttFallback,
        val orderedTiers: List<VoiceEngineContract.VoiceEngineTier>,
        override val suppressLocalVoicePrompt: Boolean = false,
    ) : VoiceEngineRoute
}

/**
 * Bridges Madhumangal to installed external ecosystem plugins (`madhu-qr`, `madhu-stt`,
 * `madhu-assistant`, `madhu-db-viewer`, `madhu-toggles`) with seamless fallback to
 * built-in ZXing QR decoding and Vosk/Android STT, while suppressing duplicate voice prompts.
 */
class ExternalPluginBridge(
    private val discovery: MadhuEcosystemPluginDiscovery,
    private val certVerifier: CallerCertVerifier? = null,
) {

    fun resolveScreenQrRoute(hints: Map<String, String> = emptyMap()): ScreenQrRoute {
        val qrPlugin = discovery.findPreferred(EcosystemPluginRole.MADHU_QR)
            ?: return ScreenQrRoute.FallbackToBuiltInZxing("External madhu-qr plugin not installed")

        if (!isAuthorized(qrPlugin)) {
            return ScreenQrRoute.FallbackToBuiltInZxing(
                "External madhu-qr failed caller certificate verification",
            )
        }

        val spec = ScreenQrContract.buildScanScreenQrSpec(hints)
        return ScreenQrRoute.DelegateToExternalMadhuQr(plugin = qrPlugin, intentSpec = spec)
    }

    fun resolveImageQrRoute(
        contentUri: String,
        mimeType: String = ScreenQrContract.MIME_TYPE_PNG,
    ): ScreenQrRoute {
        val qrPlugin = discovery.findPreferred(EcosystemPluginRole.MADHU_QR)
            ?: return ScreenQrRoute.FallbackToBuiltInZxing("External madhu-qr plugin not installed")

        if (!isAuthorized(qrPlugin)) {
            return ScreenQrRoute.FallbackToBuiltInZxing(
                "External madhu-qr failed caller certificate verification",
            )
        }

        val spec = runCatching { ScreenQrContract.buildSendImageSpec(contentUri, mimeType) }
            .getOrNull()
            ?: return ScreenQrRoute.FallbackToBuiltInZxing("Invalid content URI for pipe transfer")

        return ScreenQrRoute.DelegateToExternalMadhuQr(plugin = qrPlugin, intentSpec = spec)
    }

    fun <T> delegateScreenQrOrFallback(
        hints: Map<String, String> = emptyMap(),
        onDelegateExternal: (ScreenQrRoute.DelegateToExternalMadhuQr) -> T,
        onFallbackBuiltInZxing: (ScreenQrRoute.FallbackToBuiltInZxing) -> T,
    ): T {
        return when (val route = resolveScreenQrRoute(hints)) {
            is ScreenQrRoute.DelegateToExternalMadhuQr -> {
                runCatching { onDelegateExternal(route) }.getOrElse { err ->
                    onFallbackBuiltInZxing(
                        ScreenQrRoute.FallbackToBuiltInZxing(
                            err.message ?: "External madhu-qr delegation failed",
                        ),
                    )
                }
            }
            is ScreenQrRoute.FallbackToBuiltInZxing -> onFallbackBuiltInZxing(route)
        }
    }

    fun tryLaunchExternalScreenQr(
        context: Context,
        hints: Map<String, String> = emptyMap(),
    ): Boolean {
        return delegateScreenQrOrFallback(
            hints = hints,
            onDelegateExternal = { route ->
                val intent = toAndroidIntent(
                    spec = route.intentSpec,
                    targetPackage = route.plugin.descriptor.packageName,
                    asNewTask = context !is Activity,
                )
                context.startActivity(intent)
                true
            },
            onFallbackBuiltInZxing = { false },
        )
    }

    fun parseExternalQrResults(extras: Map<String, Any?>): List<ScreenQrContract.QrResult> =
        runCatching { ScreenQrContract.parseResults(extras) }.getOrDefault(emptyList())

    fun resolveVoiceEngineRoute(
        builtInVoskAvailable: Boolean = true,
        builtInAndroidSttAvailable: Boolean = true,
    ): VoiceEngineRoute {
        val fallbackBackend = when {
            builtInVoskAvailable -> BuiltInSttFallback.VOSK_OFFLINE
            builtInAndroidSttAvailable -> BuiltInSttFallback.ANDROID_SPEECH_RECOGNIZER
            else -> BuiltInSttFallback.UNAVAILABLE
        }

        val sttPlugin = discovery.findPreferred(EcosystemPluginRole.MADHU_STT)
        val authorizedStt = sttPlugin?.takeIf { isAuthorized(it) }

        val installedPrefixes = buildSet {
            if (authorizedStt != null) {
                add(authorizedStt.descriptor.packageName)
                add(EcosystemPackages.canonicalize(authorizedStt.descriptor.packageName))
                add(VoiceEngineContract.VoiceEngineTier.EXTERNAL_MADHU_STT.packagePrefix)
            }
            if (builtInVoskAvailable) {
                add(EcosystemPackages.MADHUMANGAL)
            }
        }
        val orderedTiers = VoiceEngineContract.resolveEngineOrder(installedPrefixes)

        return if (authorizedStt != null) {
            VoiceEngineRoute.ExternalMadhuStt(
                plugin = authorizedStt,
                orderedTiers = orderedTiers,
                fallbackBackend = fallbackBackend,
                suppressLocalVoicePrompt = true,
            )
        } else {
            VoiceEngineRoute.BuiltInStt(
                backend = fallbackBackend,
                orderedTiers = orderedTiers,
                suppressLocalVoicePrompt = false,
            )
        }
    }

    fun shouldSuppressLocalVoicePrompt(): Boolean =
        resolveVoiceEngineRoute().suppressLocalVoicePrompt

    fun findExternalAssistant(): DiscoveredEcosystemPlugin? =
        discovery.findPreferred(EcosystemPluginRole.MADHU_ASSISTANT)?.takeIf { isAuthorized(it) }

    fun findExternalDbViewer(): DiscoveredEcosystemPlugin? =
        discovery.findPreferred(EcosystemPluginRole.MADHU_DB_VIEWER)?.takeIf { isAuthorized(it) }

    fun findExternalToggles(): DiscoveredEcosystemPlugin? =
        discovery.findPreferred(EcosystemPluginRole.MADHU_TOGGLES)?.takeIf { isAuthorized(it) }

    fun toAndroidIntent(
        spec: ScreenQrContract.QrIntentSpec,
        targetPackage: String? = null,
        asNewTask: Boolean = false,
    ): Intent {
        return Intent(spec.action).apply {
            if (!spec.mimeType.isNullOrBlank()) {
                type = spec.mimeType
            }
            if (!targetPackage.isNullOrBlank()) {
                setPackage(targetPackage)
            }
            var combinedFlags = spec.flags
            if (asNewTask) {
                combinedFlags = combinedFlags or Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (combinedFlags != 0) {
                addFlags(combinedFlags)
            }
            val streamUri = spec.extras[ScreenQrContract.EXTRA_STREAM] as? String
            if (!streamUri.isNullOrBlank()) {
                putExtra(Intent.EXTRA_STREAM, Uri.parse(streamUri))
            }
            val pipeUri = spec.extras[ScreenQrContract.EXTRA_PIPE_URI] as? String
            if (!pipeUri.isNullOrBlank()) {
                putExtra(ScreenQrContract.EXTRA_PIPE_URI, pipeUri)
            }
            val hints = spec.extras[ScreenQrContract.EXTRA_CALLER_HINTS] as? Map<*, *>
            if (!hints.isNullOrEmpty()) {
                val bundle = Bundle()
                for ((k, v) in hints) {
                    val key = k?.toString() ?: continue
                    val value = v?.toString() ?: continue
                    bundle.putString(key, value)
                }
                putExtra(ScreenQrContract.EXTRA_CALLER_HINTS, bundle)
            }
        }
    }

    private fun isAuthorized(plugin: DiscoveredEcosystemPlugin): Boolean {
        val verifier = certVerifier ?: return true
        return verifier.verifyPackage(plugin.descriptor.packageName).authorized
    }

    companion object {
        fun fromContext(
            context: Context,
            trustedCallers: Collection<CallerAuthSpec.TrustedCallerEntry> = emptyList(),
        ): ExternalPluginBridge {
            val verifier = if (trustedCallers.isNotEmpty()) {
                CallerCertVerifier.fromContext(context, trustedCallers)
            } else {
                null
            }
            return ExternalPluginBridge(
                discovery = MadhuEcosystemPluginDiscovery.fromContext(context),
                certVerifier = verifier,
            )
        }

        fun shouldSuppressDuplicateVoicePrompt(context: Context): Boolean =
            runCatching { fromContext(context).shouldSuppressLocalVoicePrompt() }
                .getOrDefault(false)
    }
}
