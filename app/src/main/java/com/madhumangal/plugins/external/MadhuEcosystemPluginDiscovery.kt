package com.madhumangal.plugins.external

import android.content.Context
import android.content.Intent
import android.content.pm.ComponentInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import dev.madhu.contract.EcosystemPackages
import dev.madhu.contract.PluginMetadataContract
import dev.madhu.contract.ScreenQrContract
import dev.madhu.contract.VoiceEngineContract

/** Known first-party / ecosystem plugin roles discoverable via [PluginMetadataContract]. */
enum class EcosystemPluginRole(
    val id: String,
    val expectedCapability: PluginMetadataContract.PluginCapability,
    val canonicalPackagePrefixes: Set<String>,
    val officialPackagePrefixes: Set<String>,
) {
    MADHU_QR(
        id = "madhu-qr",
        expectedCapability = PluginMetadataContract.PluginCapability.SCREEN_TOOL,
        canonicalPackagePrefixes = setOf(EcosystemPackages.MADHU_QR),
        officialPackagePrefixes = setOf(
            EcosystemPackages.MADHU_QR,
            EcosystemPackages.LEGACY_MADHU_QR,
            "dev.madhu.qr",
        ),
    ),
    MADHU_STT(
        id = "madhu-stt",
        expectedCapability = PluginMetadataContract.PluginCapability.VOICE_ENGINE,
        canonicalPackagePrefixes = setOf(EcosystemPackages.MADHU_STT),
        officialPackagePrefixes = setOf(
            EcosystemPackages.MADHU_STT,
            EcosystemPackages.LEGACY_MADHU_STT,
            "dev.madhu.stt",
        ),
    ),
    MADHU_ASSISTANT(
        id = "madhu-assistant",
        expectedCapability = PluginMetadataContract.PluginCapability.TEXT_ACTION,
        canonicalPackagePrefixes = setOf(EcosystemPackages.MADHU_ASSISTANT),
        officialPackagePrefixes = setOf(
            EcosystemPackages.MADHU_ASSISTANT,
            EcosystemPackages.LEGACY_MADHU_ASSISTANT,
            "dev.madhu.assistant",
            "dev.madhu.assist",
        ),
    ),
    MADHU_DB_VIEWER(
        id = "madhu-db-viewer",
        expectedCapability = PluginMetadataContract.PluginCapability.DB_INSPECTOR,
        canonicalPackagePrefixes = setOf(EcosystemPackages.MADHU_DB_VIEWER),
        officialPackagePrefixes = setOf(
            EcosystemPackages.MADHU_DB_VIEWER,
            EcosystemPackages.LEGACY_MADHU_DB_VIEWER,
            "dev.madhu.db",
            "dev.madhu.dbviewer",
        ),
    ),
    MADHU_TOGGLES(
        id = "madhu-toggles",
        expectedCapability = PluginMetadataContract.PluginCapability.TEXT_ACTION,
        canonicalPackagePrefixes = setOf(EcosystemPackages.MADHU_TOGGLES),
        officialPackagePrefixes = setOf(
            EcosystemPackages.MADHU_TOGGLES,
            EcosystemPackages.LEGACY_MADHU_TOGGLES,
            "dev.madhu.toggles",
        ),
    ),
}

/** Raw component metadata extracted from PackageManager or supplied in pure-JVM tests. */
data class RawDiscoveredComponent(
    val packageName: String,
    val componentName: String,
    val metaData: Map<String, Any?>,
    val isService: Boolean = false,
    val exported: Boolean = true,
    val enabled: Boolean = true,
)

/** Abstraction allowing pure-JVM unit testing without Android PackageManager runtime. */
fun interface PluginComponentSource {
    fun queryDiscoverableComponents(): List<RawDiscoveredComponent>
}

/** Validated ecosystem plugin entry paired with its classified role and deterministic priority rank. */
data class DiscoveredEcosystemPlugin(
    val role: EcosystemPluginRole?,
    val descriptor: PluginMetadataContract.PluginDescriptor,
    val isService: Boolean,
    val priorityRank: Int,
)

/**
 * Discovers installed ecosystem and third-party plugins via `<intent-filter>`
 * (`dev.madhu.action.DISCOVER_PLUGIN`) and `<meta-data>` per [PluginMetadataContract].
 */
class MadhuEcosystemPluginDiscovery(
    private val componentSource: PluginComponentSource,
    private val selfPackageName: String? = null,
) {
    fun discoverAll(): List<DiscoveredEcosystemPlugin> {
        val rawComponents = runCatching { componentSource.queryDiscoverableComponents() }
            .getOrDefault(emptyList())
        val seenKeys = HashSet<String>()
        val discovered = ArrayList<DiscoveredEcosystemPlugin>()

        for (raw in rawComponents) {
            if (!raw.exported || !raw.enabled) continue
            val pkg = raw.packageName.trim()
            val cls = raw.componentName.trim()
            if (pkg.isEmpty() || cls.isEmpty()) continue
            if (selfPackageName != null && pkg == selfPackageName) continue

            val dedupKey = "$pkg/$cls"
            if (!seenKeys.add(dedupKey)) continue

            val descriptor = runCatching {
                PluginMetadataContract.parseAndValidate(
                    packageName = pkg,
                    componentName = cls,
                    metaData = raw.metaData,
                )
            }.getOrNull() ?: continue

            val role = classifyRole(descriptor)
            val priorityRank = computePriorityRank(descriptor, role)
            discovered.add(
                DiscoveredEcosystemPlugin(
                    role = role,
                    descriptor = descriptor,
                    isService = raw.isService,
                    priorityRank = priorityRank,
                ),
            )
        }

        return discovered.sortedWith(
            compareBy<DiscoveredEcosystemPlugin>(
                { it.priorityRank },
                { it.descriptor.packageName },
                { it.descriptor.componentName },
            ),
        )
    }

    fun discoverByRole(role: EcosystemPluginRole): List<DiscoveredEcosystemPlugin> =
        discoverAll().filter { it.role == role }

    fun discoverByCapability(
        capability: PluginMetadataContract.PluginCapability,
    ): List<DiscoveredEcosystemPlugin> =
        discoverAll().filter { it.descriptor.capability == capability }

    fun findPreferred(role: EcosystemPluginRole): DiscoveredEcosystemPlugin? =
        discoverByRole(role).firstOrNull()

    fun discoverKnownRoles(): Map<EcosystemPluginRole, List<DiscoveredEcosystemPlugin>> {
        val all = discoverAll()
        val grouped = LinkedHashMap<EcosystemPluginRole, List<DiscoveredEcosystemPlugin>>()
        for (role in EcosystemPluginRole.entries) {
            val matches = all.filter { it.role == role }
            if (matches.isNotEmpty()) {
                grouped[role] = matches
            }
        }
        return grouped
    }

    fun resolveVoiceEngineOrder(includeMadhumangalFallback: Boolean = true): List<VoiceEngineContract.VoiceEngineTier> {
        val packages = discoverByRole(EcosystemPluginRole.MADHU_STT)
            .map { it.descriptor.packageName }
            .toMutableSet()
        if (includeMadhumangalFallback) {
            packages.add(VoiceEngineContract.VoiceEngineTier.MADHUMANGAL_FALLBACK.packagePrefix)
        }
        return VoiceEngineContract.resolveEngineOrder(packages)
    }

    companion object {
        fun fromContext(context: Context): MadhuEcosystemPluginDiscovery {
            val appCtx = context.applicationContext ?: context
            return MadhuEcosystemPluginDiscovery(
                componentSource = PackageManagerPluginComponentSource(appCtx.packageManager),
                selfPackageName = appCtx.packageName,
            )
        }

        internal fun classifyRole(
            descriptor: PluginMetadataContract.PluginDescriptor,
        ): EcosystemPluginRole? {
            val pkg = descriptor.packageName.lowercase()
            val name = descriptor.displayName.lowercase()
            val action = descriptor.entrypointAction.lowercase()

            return when (descriptor.capability) {
                PluginMetadataContract.PluginCapability.SCREEN_TOOL -> {
                    val isQr = matchesAnyPrefix(pkg, EcosystemPluginRole.MADHU_QR.officialPackagePrefixes) ||
                        descriptor.entrypointAction == ScreenQrContract.ACTION_SCAN_SCREEN_QR ||
                        pkg.contains("qr") ||
                        name.contains("qr") ||
                        action.contains("qr")
                    if (isQr) EcosystemPluginRole.MADHU_QR else null
                }
                PluginMetadataContract.PluginCapability.VOICE_ENGINE -> {
                    val isStt = matchesAnyPrefix(pkg, EcosystemPluginRole.MADHU_STT.officialPackagePrefixes) ||
                        descriptor.entrypointAction == VoiceEngineContract.ACTION_BIND_VOICE_SERVICE ||
                        pkg.contains("stt") ||
                        name.contains("stt") ||
                        name.contains("voice")
                    if (isStt) EcosystemPluginRole.MADHU_STT else null
                }
                PluginMetadataContract.PluginCapability.DB_INSPECTOR -> EcosystemPluginRole.MADHU_DB_VIEWER
                PluginMetadataContract.PluginCapability.TEXT_ACTION -> {
                    val isToggles = matchesAnyPrefix(pkg, EcosystemPluginRole.MADHU_TOGGLES.officialPackagePrefixes) ||
                        pkg.contains("toggle") ||
                        name.contains("toggle") ||
                        action.contains("toggle")
                    if (isToggles) {
                        EcosystemPluginRole.MADHU_TOGGLES
                    } else {
                        val isAssistant = matchesAnyPrefix(pkg, EcosystemPluginRole.MADHU_ASSISTANT.officialPackagePrefixes) ||
                            pkg.contains("assistant") ||
                            pkg.contains("assist") ||
                            name.contains("assistant") ||
                            action.contains("assist")
                        if (isAssistant) EcosystemPluginRole.MADHU_ASSISTANT else null
                    }
                }
            }
        }

        private fun matchesAnyPrefix(packageName: String, prefixes: Set<String>): Boolean =
            prefixes.any { prefix -> packageName == prefix || packageName.startsWith("$prefix.") }

        private fun computePriorityRank(
            descriptor: PluginMetadataContract.PluginDescriptor,
            role: EcosystemPluginRole?,
        ): Int {
            val pkg = descriptor.packageName.lowercase()
            if (role != null && matchesAnyPrefix(pkg, role.canonicalPackagePrefixes)) {
                return 0
            }
            if (role != null && matchesAnyPrefix(pkg, role.officialPackagePrefixes)) {
                return 1
            }
            if (pkg.startsWith("${EcosystemPackages.CANONICAL_NAMESPACE}.") ||
                pkg.startsWith("${EcosystemPackages.LEGACY_NAMESPACE}.") ||
                pkg.startsWith("dev.madhu.")
            ) {
                return 2
            }
            return 3
        }
    }
}

private class PackageManagerPluginComponentSource(
    private val packageManager: PackageManager,
) : PluginComponentSource {

    override fun queryDiscoverableComponents(): List<RawDiscoveredComponent> {
        val intent = Intent(PluginMetadataContract.ACTION_DISCOVER_PLUGIN)
        val out = ArrayList<RawDiscoveredComponent>()

        val activities = queryActivitiesCompat(intent)
        for (info in activities) {
            val componentInfo = info.activityInfo ?: continue
            toRawComponent(componentInfo, isService = false)?.let(out::add)
        }

        val services = queryServicesCompat(intent)
        for (info in services) {
            val componentInfo = info.serviceInfo ?: continue
            toRawComponent(componentInfo, isService = true)?.let(out::add)
        }

        return out
    }

    private fun queryActivitiesCompat(intent: Intent) = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, PackageManager.GET_META_DATA)
        }
    }.getOrDefault(emptyList())

    private fun queryServicesCompat(intent: Intent) = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentServices(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentServices(intent, PackageManager.GET_META_DATA)
        }
    }.getOrDefault(emptyList())

    private fun toRawComponent(componentInfo: ComponentInfo, isService: Boolean): RawDiscoveredComponent? {
        val pkg = componentInfo.packageName?.takeIf { it.isNotBlank() } ?: return null
        val cls = componentInfo.name?.takeIf { it.isNotBlank() } ?: return null
        return RawDiscoveredComponent(
            packageName = pkg,
            componentName = cls,
            metaData = bundleToMap(componentInfo.metaData),
            isService = isService,
            exported = componentInfo.exported,
            enabled = componentInfo.enabled,
        )
    }

    private fun bundleToMap(bundle: Bundle?): Map<String, Any?> {
        if (bundle == null || bundle.isEmpty) return emptyMap()
        val result = LinkedHashMap<String, Any?>()
        for (key in bundle.keySet()) {
            @Suppress("DEPRECATION")
            result[key] = bundle.get(key)
        }
        return result
    }
}
