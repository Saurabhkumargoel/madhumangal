package com.madhumangal.plugins.external

import dev.madhu.contract.CallerAuthSpec
import dev.madhu.contract.EcosystemPackages
import dev.madhu.contract.PluginMetadataContract
import dev.madhu.contract.ScreenQrContract
import dev.madhu.contract.VoiceEngineContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MadhuEcosystemPluginDiscoveryTest {

    @Test
    fun `discovers all five ecosystem plugin roles and sorts by deterministic priority`() {
        val components = listOf(
            RawDiscoveredComponent(
                packageName = "com.thirdparty.qrscanner",
                componentName = "com.thirdparty.qrscanner.ScanActivity",
                metaData = meta(
                    capability = PluginMetadataContract.PluginCapability.SCREEN_TOOL.key,
                    displayName = "Third-Party QR Tool",
                    entrypoint = "com.thirdparty.qrscanner.SCAN",
                ),
            ),
            RawDiscoveredComponent(
                packageName = EcosystemPackages.LEGACY_MADHU_QR,
                componentName = "com.madhumangal.qr.LegacyQrActivity",
                metaData = meta(
                    capability = PluginMetadataContract.PluginCapability.SCREEN_TOOL.key,
                    displayName = "Legacy Madhu QR",
                    entrypoint = ScreenQrContract.ACTION_SCAN_SCREEN_QR,
                ),
            ),
            RawDiscoveredComponent(
                packageName = EcosystemPackages.MADHU_QR,
                componentName = "io.github.fossrevive.qr.ScreenQrActivity",
                metaData = meta(
                    capability = PluginMetadataContract.PluginCapability.SCREEN_TOOL.key,
                    displayName = "Madhu QR",
                    entrypoint = ScreenQrContract.ACTION_SCAN_SCREEN_QR,
                ),
            ),
            RawDiscoveredComponent(
                packageName = EcosystemPackages.MADHU_STT,
                componentName = "io.github.fossrevive.stt.VoiceService",
                isService = true,
                metaData = meta(
                    capability = PluginMetadataContract.PluginCapability.VOICE_ENGINE.key,
                    displayName = "Madhu STT",
                    entrypoint = VoiceEngineContract.ACTION_BIND_VOICE_SERVICE,
                ),
            ),
            RawDiscoveredComponent(
                packageName = EcosystemPackages.MADHU_ASSISTANT,
                componentName = "io.github.fossrevive.assistant.AssistActivity",
                metaData = meta(
                    capability = PluginMetadataContract.PluginCapability.TEXT_ACTION.key,
                    displayName = "Madhu Assistant",
                    entrypoint = "io.github.fossrevive.assistant.ACTION_RUN",
                ),
            ),
            RawDiscoveredComponent(
                packageName = EcosystemPackages.MADHU_DB_VIEWER,
                componentName = "io.github.fossrevive.dbviewer.DbInspectorActivity",
                metaData = meta(
                    capability = PluginMetadataContract.PluginCapability.DB_INSPECTOR.key,
                    displayName = "Madhu DB Viewer",
                    entrypoint = "io.github.fossrevive.dbviewer.ACTION_INSPECT",
                ),
            ),
            RawDiscoveredComponent(
                packageName = EcosystemPackages.MADHU_TOGGLES,
                componentName = "io.github.fossrevive.toggles.TogglesActivity",
                metaData = meta(
                    capability = PluginMetadataContract.PluginCapability.TEXT_ACTION.key,
                    displayName = "Madhu Toggles",
                    entrypoint = "io.github.fossrevive.toggles.ACTION_TOGGLE",
                ),
            ),
        )

        val discovery = MadhuEcosystemPluginDiscovery(
            componentSource = PluginComponentSource { components },
            selfPackageName = EcosystemPackages.MADHUMANGAL,
        )

        val all = discovery.discoverAll()
        assertEquals(7, all.size)

        // Canonical io.github.fossrevive.qr outranks legacy com.madhumangal.qr, which outranks third-party QR tool
        val qrPlugins = discovery.discoverByRole(EcosystemPluginRole.MADHU_QR)
        assertEquals(3, qrPlugins.size)
        assertEquals(EcosystemPackages.MADHU_QR, qrPlugins[0].descriptor.packageName)
        assertEquals(0, qrPlugins[0].priorityRank)
        assertEquals(EcosystemPackages.LEGACY_MADHU_QR, qrPlugins[1].descriptor.packageName)
        assertEquals(1, qrPlugins[1].priorityRank)
        assertEquals("com.thirdparty.qrscanner", qrPlugins[2].descriptor.packageName)
        assertEquals(3, qrPlugins[2].priorityRank)

        val knownRoles = discovery.discoverKnownRoles()
        assertEquals(EcosystemPluginRole.entries.toSet(), knownRoles.keys)
        assertEquals(EcosystemPackages.MADHU_STT, discovery.findPreferred(EcosystemPluginRole.MADHU_STT)?.descriptor?.packageName)
        assertEquals(EcosystemPackages.MADHU_ASSISTANT, discovery.findPreferred(EcosystemPluginRole.MADHU_ASSISTANT)?.descriptor?.packageName)
        assertEquals(EcosystemPackages.MADHU_DB_VIEWER, discovery.findPreferred(EcosystemPluginRole.MADHU_DB_VIEWER)?.descriptor?.packageName)
        assertEquals(EcosystemPackages.MADHU_TOGGLES, discovery.findPreferred(EcosystemPluginRole.MADHU_TOGGLES)?.descriptor?.packageName)

        val voiceOrder = discovery.resolveVoiceEngineOrder()
        assertEquals(
            listOf(
                VoiceEngineContract.VoiceEngineTier.EXTERNAL_MADHU_STT,
                VoiceEngineContract.VoiceEngineTier.MADHUMANGAL_FALLBACK,
                VoiceEngineContract.VoiceEngineTier.SYSTEM_SPEECH_RECOGNIZER,
            ),
            voiceOrder,
        )
    }

    @Test
    fun `filters invalid metadata, unexported components, self package, and handles source exceptions without crashing`() {
        val components = listOf(
            RawDiscoveredComponent(
                packageName = EcosystemPackages.MADHUMANGAL,
                componentName = "com.madhumangal.SelfPlugin",
                metaData = meta("screen_tool", "Self", "self.ACTION"),
            ),
            RawDiscoveredComponent(
                packageName = "${EcosystemPackages.MADHU_QR}.v2",
                componentName = "io.github.fossrevive.qr.v2.FutureActivity",
                metaData = meta("screen_tool", "Future QR", "future.ACTION", version = 99),
            ),
            RawDiscoveredComponent(
                packageName = "${EcosystemPackages.MADHU_QR}.hidden",
                componentName = "io.github.fossrevive.qr.hidden.HiddenActivity",
                exported = false,
                metaData = meta("screen_tool", "Hidden QR", "hidden.ACTION"),
            ),
            RawDiscoveredComponent(
                packageName = "${EcosystemPackages.MADHU_QR}.bad",
                componentName = "io.github.fossrevive.qr.bad.BadActivity",
                metaData = mapOf(PluginMetadataContract.META_CONTRACT_VERSION to 1),
            ),
        )

        val filtered = MadhuEcosystemPluginDiscovery(
            componentSource = PluginComponentSource { components },
            selfPackageName = EcosystemPackages.MADHUMANGAL,
        )
        assertTrue(filtered.discoverAll().isEmpty())
        assertNull(filtered.findPreferred(EcosystemPluginRole.MADHU_QR))

        val crashing = MadhuEcosystemPluginDiscovery(
            componentSource = PluginComponentSource { throw IllegalStateException("PackageManager died") },
        )
        assertTrue(crashing.discoverAll().isEmpty())
        assertTrue(crashing.discoverKnownRoles().isEmpty())
        assertEquals(
            listOf(
                VoiceEngineContract.VoiceEngineTier.MADHUMANGAL_FALLBACK,
                VoiceEngineContract.VoiceEngineTier.SYSTEM_SPEECH_RECOGNIZER,
            ),
            crashing.resolveVoiceEngineOrder(),
        )
    }

    @Test
    fun `delegates screen QR to installed madhu-qr and falls back seamlessly to built-in ZXing when absent`() {
        val absentBridge = ExternalPluginBridge(
            discovery = MadhuEcosystemPluginDiscovery(PluginComponentSource { emptyList() }),
        )
        val absentRoute = absentBridge.resolveScreenQrRoute(hints = mapOf("source" to "voice"))
        assertTrue(absentRoute is ScreenQrRoute.FallbackToBuiltInZxing)

        var fallbackCount = 0
        val outcomeAbsent = absentBridge.delegateScreenQrOrFallback(
            onDelegateExternal = { "external" },
            onFallbackBuiltInZxing = {
                fallbackCount++
                "builtin-zxing"
            },
        )
        assertEquals("builtin-zxing", outcomeAbsent)
        assertEquals(1, fallbackCount)

        val installedDiscovery = MadhuEcosystemPluginDiscovery(
            PluginComponentSource {
                listOf(
                    RawDiscoveredComponent(
                        packageName = EcosystemPackages.MADHU_QR,
                        componentName = "io.github.fossrevive.qr.ScanActivity",
                        metaData = meta(
                            capability = PluginMetadataContract.PluginCapability.SCREEN_TOOL.key,
                            displayName = "Madhu QR",
                            entrypoint = ScreenQrContract.ACTION_SCAN_SCREEN_QR,
                        ),
                    ),
                )
            },
        )
        val installedBridge = ExternalPluginBridge(discovery = installedDiscovery)
        val installedRoute = installedBridge.resolveScreenQrRoute(hints = mapOf("lang" to "hi"))
        assertTrue(installedRoute is ScreenQrRoute.DelegateToExternalMadhuQr)
        val delegated = installedRoute as ScreenQrRoute.DelegateToExternalMadhuQr
        assertEquals(EcosystemPackages.MADHU_QR, delegated.plugin.descriptor.packageName)
        assertEquals(ScreenQrContract.ACTION_SCAN_SCREEN_QR, delegated.intentSpec.action)

        val pipeRoute = installedBridge.resolveImageQrRoute(
            contentUri = ScreenQrContract.buildPipeUri(EcosystemPackages.MADHUMANGAL, "frame-1"),
        )
        assertTrue(pipeRoute is ScreenQrRoute.DelegateToExternalMadhuQr)
        assertEquals(
            ScreenQrContract.ACTION_SEND,
            (pipeRoute as ScreenQrRoute.DelegateToExternalMadhuQr).intentSpec.action,
        )

        // Even if external launch throws, bridge falls back cleanly to built-in ZXing without crashing.
        val recovered = installedBridge.delegateScreenQrOrFallback(
            onDelegateExternal = { throw SecurityException("Permission denied") },
            onFallbackBuiltInZxing = { "builtin-zxing-recovered" },
        )
        assertEquals("builtin-zxing-recovered", recovered)
    }

    @Test
    fun `detects external madhu-stt without duplicate voice prompts and falls back cleanly to Vosk or Android STT`() {
        val absentBridge = ExternalPluginBridge(
            discovery = MadhuEcosystemPluginDiscovery(PluginComponentSource { emptyList() }),
        )

        val voskFallback = absentBridge.resolveVoiceEngineRoute(
            builtInVoskAvailable = true,
            builtInAndroidSttAvailable = true,
        )
        assertTrue(voskFallback is VoiceEngineRoute.BuiltInStt)
        assertEquals(BuiltInSttFallback.VOSK_OFFLINE, (voskFallback as VoiceEngineRoute.BuiltInStt).backend)
        assertFalse(voskFallback.suppressLocalVoicePrompt)
        assertFalse(absentBridge.shouldSuppressLocalVoicePrompt())

        val androidSttFallback = absentBridge.resolveVoiceEngineRoute(
            builtInVoskAvailable = false,
            builtInAndroidSttAvailable = true,
        )
        assertTrue(androidSttFallback is VoiceEngineRoute.BuiltInStt)
        assertEquals(
            BuiltInSttFallback.ANDROID_SPEECH_RECOGNIZER,
            (androidSttFallback as VoiceEngineRoute.BuiltInStt).backend,
        )
        assertFalse(androidSttFallback.suppressLocalVoicePrompt)

        val sttDiscovery = MadhuEcosystemPluginDiscovery(
            PluginComponentSource {
                listOf(
                    RawDiscoveredComponent(
                        packageName = EcosystemPackages.LEGACY_MADHU_STT,
                        componentName = "com.madhumangal.stt.MadhuVoiceService",
                        isService = true,
                        metaData = meta(
                            capability = PluginMetadataContract.PluginCapability.VOICE_ENGINE.key,
                            displayName = "Madhu STT",
                            entrypoint = VoiceEngineContract.ACTION_BIND_VOICE_SERVICE,
                        ),
                    ),
                )
            },
        )
        val sttBridge = ExternalPluginBridge(discovery = sttDiscovery)
        val externalRoute = sttBridge.resolveVoiceEngineRoute(
            builtInVoskAvailable = true,
            builtInAndroidSttAvailable = true,
        )
        assertTrue(externalRoute is VoiceEngineRoute.ExternalMadhuStt)
        val ext = externalRoute as VoiceEngineRoute.ExternalMadhuStt
        assertEquals(EcosystemPackages.LEGACY_MADHU_STT, ext.plugin.descriptor.packageName)
        assertEquals(VoiceEngineContract.VoiceEngineTier.EXTERNAL_MADHU_STT, ext.orderedTiers.first())
        assertTrue(ext.suppressLocalVoicePrompt)
        assertTrue(sttBridge.shouldSuppressLocalVoicePrompt())
    }

    @Test
    fun `CallerCertVerifier enforces CallerAuthSpec SHA-256 allowlist across canonical and legacy aliases`() {
        val validDigest = "01:23:45:67:89:ab:cd:ef:01:23:45:67:89:ab:cd:ef:01:23:45:67:89:ab:cd:ef:01:23:45:67:89:ab:cd:ef"
        val wrongDigest = "ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff:ff"

        val allowlist = CallerCertVerifier.buildAllowlist(
            listOf(
                CallerAuthSpec.TrustedCallerEntry(
                    packageName = EcosystemPackages.MADHU_QR,
                    sha256CertFingerprints = setOf(validDigest),
                ),
            ),
        )
        val verifier = CallerCertVerifier(
            allowlist = allowlist,
            packageResolver = CallingPackageResolver { uid ->
                when (uid) {
                    10042 -> listOf(EcosystemPackages.MADHU_QR)
                    10043 -> listOf(EcosystemPackages.LEGACY_MADHU_QR)
                    10099 -> listOf("com.spoofed.caller")
                    else -> emptyList()
                }
            },
            certProvider = PackageCertDigestProvider { pkg ->
                when (pkg) {
                    EcosystemPackages.MADHU_QR,
                    EcosystemPackages.LEGACY_MADHU_QR -> setOf(CallerAuthSpec.normalizeSha256(validDigest))
                    "com.spoofed.caller" -> setOf(CallerAuthSpec.normalizeSha256(wrongDigest))
                    else -> emptySet()
                }
            },
        )

        assertFalse(verifier.requiresSignatureProtectionLevel)
        assertFalse(verifier.trustsBareIntentCallerExtras)

        val trusted = verifier.verifyCallingUid(10042)
        assertTrue(trusted.authorized)
        assertEquals(EcosystemPackages.MADHU_QR, trusted.packageName)
        assertNotNull(trusted.matchedSha256)

        val trustedLegacy = verifier.verifyCallingUid(10043)
        assertTrue(trustedLegacy.authorized)
        assertEquals(EcosystemPackages.LEGACY_MADHU_QR, trustedLegacy.packageName)

        val untrusted = verifier.verifyCallingUid(10099)
        assertFalse(untrusted.authorized)

        val unknownUid = verifier.verifyCallingUid(99999)
        assertFalse(unknownUid.authorized)

        // Bridge rejects external plugin when cert verifier rejects its package and falls back cleanly.
        val qrDiscovery = MadhuEcosystemPluginDiscovery(
            PluginComponentSource {
                listOf(
                    RawDiscoveredComponent(
                        packageName = EcosystemPackages.MADHU_QR,
                        componentName = "io.github.fossrevive.qr.ScanActivity",
                        metaData = meta("screen_tool", "Madhu QR", ScreenQrContract.ACTION_SCAN_SCREEN_QR),
                    ),
                )
            },
        )
        val strictVerifier = CallerCertVerifier(
            allowlist = CallerCertVerifier.buildAllowlist(
                listOf(CallerAuthSpec.TrustedCallerEntry(EcosystemPackages.MADHU_QR, setOf(wrongDigest))),
            ),
            packageResolver = CallingPackageResolver { listOf(EcosystemPackages.MADHU_QR) },
            certProvider = PackageCertDigestProvider { setOf(CallerAuthSpec.normalizeSha256(validDigest)) },
        )
        val strictBridge = ExternalPluginBridge(discovery = qrDiscovery, certVerifier = strictVerifier)
        assertTrue(strictBridge.resolveScreenQrRoute() is ScreenQrRoute.FallbackToBuiltInZxing)
    }

    private fun meta(
        capability: String,
        displayName: String,
        entrypoint: String,
        version: Int = PluginMetadataContract.CURRENT_CONTRACT_VERSION,
    ): Map<String, Any?> = mapOf(
        PluginMetadataContract.META_CONTRACT_VERSION to version,
        PluginMetadataContract.META_CAPABILITY to capability,
        PluginMetadataContract.META_DISPLAY_NAME to displayName,
        PluginMetadataContract.META_ENTRYPOINT_ACTION to entrypoint,
    )
}
