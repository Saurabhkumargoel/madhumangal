package com.madhumangal.plugins.llm.lan

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withTimeoutOrNull

data class DiscoveredLanService(
    val serviceName: String,
    val serviceType: String,
    val hostAddress: String,
    val port: Int
) {
    fun toBaseUrl(): String = "http://$hostAddress:$port"
}

/**
 * Optional Android NsdManager mDNS browser for discovering Ollama/OpenAI-compatible LAN servers.
 */
class LanNsdDiscovery(
    private val context: Context
) {
    fun discoverServices(
        serviceTypes: List<String> = DEFAULT_SERVICE_TYPES
    ): Flow<DiscoveredLanService> = callbackFlow {
        val nsdManager = runCatching {
            context.getSystemService(Context.NSD_SERVICE) as? NsdManager
        }.getOrNull()

        if (nsdManager == null) {
            close()
            return@callbackFlow
        }

        val listeners = mutableListOf<NsdManager.DiscoveryListener>()
        for (serviceType in serviceTypes) {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) = Unit

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    runCatching {
                        @Suppress("DEPRECATION")
                        nsdManager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit
                            override fun onServiceResolved(resolved: NsdServiceInfo) {
                                @Suppress("DEPRECATION")
                                val host = resolved.host?.hostAddress ?: return
                                trySend(
                                    DiscoveredLanService(
                                        serviceName = resolved.serviceName,
                                        serviceType = resolved.serviceType,
                                        hostAddress = host,
                                        port = resolved.port
                                    )
                                )
                            }
                        })
                    }
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
                override fun onDiscoveryStopped(serviceType: String) = Unit
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    runCatching { nsdManager.stopServiceDiscovery(this) }
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            }

            val started = runCatching {
                nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                true
            }.getOrDefault(false)
            if (started) {
                listeners.add(listener)
            }
        }

        awaitClose {
            for (listener in listeners) {
                runCatching { nsdManager.stopServiceDiscovery(listener) }
            }
        }
    }

    suspend fun discoverOnce(timeoutMs: Long = 3_000L): List<DiscoveredLanService> {
        val collected = mutableListOf<DiscoveredLanService>()
        withTimeoutOrNull(timeoutMs) {
            discoverServices().collect { service ->
                collected.add(service)
            }
        }
        return collected.distinctBy { "${it.hostAddress}:${it.port}" }
    }

    companion object {
        val DEFAULT_SERVICE_TYPES = listOf("_ollama._tcp.", "_http._tcp.")
    }
}
