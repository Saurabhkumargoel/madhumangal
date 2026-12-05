package com.madhumangal.plugins.trigger.geofence

import android.content.Context
import com.madhumangal.core.database.ScheduledTrigger
import com.madhumangal.core.database.ScheduledTriggerDao
import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.automation.ContextTriggerPlugin
import com.madhumangal.core.pluginapi.automation.TriggerFiredEvent
import com.madhumangal.core.pluginapi.automation.TriggerSpec
import com.madhumangal.core.pluginapi.automation.TriggerType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class GeofenceRegion(
    val triggerId: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double,
    val placeLabel: String,
    val actionPayloadJson: String,
    val enabled: Boolean = true
)

/**
 * Contextual geofence trigger plugin evaluating coordinates via Haversine distance
 * against Room-backed active geofence regions without Play Services.
 */
@Singleton
class GeofenceTriggerPlugin internal constructor(
    private val locationEngine: LocationEngine,
    private val scheduledTriggerDao: ScheduledTriggerDao
) : ContextTriggerPlugin {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        scheduledTriggerDao: ScheduledTriggerDao
    ) : this(NativeAndroidLocationEngine(context), scheduledTriggerDao)

    override val pluginId: String = PLUGIN_ID
    override val displayName: String = "Geofence Context Trigger"
    override val category: PluginCategory = PluginCategory.TRIGGER
    override val supportedTypes: Set<TriggerType> = setOf(TriggerType.GEOFENCE)

    private val activeGeofences = ConcurrentHashMap<String, GeofenceRegion>()
    private val _firedEvents = MutableSharedFlow<TriggerFiredEvent>(extraBufferCapacity = 32)

    override suspend fun healthCheck(): PluginHealth {
        return when {
            !locationEngine.hasLocationPermission() -> PluginHealth.Unavailable(
                reason = "Location permission denied",
                actionRequired = "Grant ACCESS_FINE_LOCATION or ACCESS_COARSE_LOCATION"
            )
            !locationEngine.hasBackgroundLocationPermission() -> PluginHealth.Degraded(
                reason = "ACCESS_BACKGROUND_LOCATION denied; foreground evaluation only"
            )
            else -> PluginHealth.Healthy
        }
    }

    override suspend fun register(spec: TriggerSpec): Result<Unit> = runCatching {
        require(spec.type in supportedTypes) {
            "Unsupported trigger type for geofence plugin: ${spec.type}"
        }
        require(spec.triggerId.isNotBlank()) { "triggerId must not be blank" }

        val json = JSONObject(spec.conditionJson)
        require(json.has("latitude") && json.has("longitude")) {
            "Geofence conditionJson must contain latitude and longitude"
        }
        val latitude = json.getDouble("latitude")
        val longitude = json.getDouble("longitude")
        require(latitude in -90.0..90.0) { "Latitude out of bounds: $latitude" }
        require(longitude in -180.0..180.0) { "Longitude out of bounds: $longitude" }

        val radiusMeters = json.optDouble("radiusMeters", DEFAULT_RADIUS_METERS)
        require(radiusMeters > 0.0) { "radiusMeters must be > 0" }
        val placeLabel = json.optString("placeLabel").trim().ifBlank { "Geofence ${spec.triggerId}" }

        val region = GeofenceRegion(
            triggerId = spec.triggerId,
            latitude = latitude,
            longitude = longitude,
            radiusMeters = radiusMeters,
            placeLabel = placeLabel,
            actionPayloadJson = spec.actionPayloadJson,
            enabled = spec.enabled
        )

        scheduledTriggerDao.upsert(
            ScheduledTrigger(
                id = spec.triggerId,
                triggerType = TriggerType.GEOFENCE.name,
                title = placeLabel,
                conditionJson = spec.conditionJson,
                actionPayloadJson = spec.actionPayloadJson,
                nextFireAtMs = null,
                enabled = spec.enabled,
                createdAtMs = System.currentTimeMillis()
            )
        )

        if (spec.enabled) {
            activeGeofences[spec.triggerId] = region
        } else {
            activeGeofences.remove(spec.triggerId)
        }
    }

    override suspend fun unregister(triggerId: String): Result<Unit> = runCatching {
        activeGeofences.remove(triggerId)
        scheduledTriggerDao.setEnabled(triggerId, enabled = false)
    }

    suspend fun evaluateLocation(
        latitude: Double,
        longitude: Double,
        nowMs: Long = System.currentTimeMillis()
    ): List<TriggerFiredEvent> {
        val fired = mutableListOf<TriggerFiredEvent>()
        for (region in activeGeofences.values) {
            if (!region.enabled) continue
            val distance = locationEngine.haversineMeters(
                latitude,
                longitude,
                region.latitude,
                region.longitude
            )
            if (distance <= region.radiusMeters) {
                val contextJson = JSONObject().apply {
                    put("triggerId", region.triggerId)
                    put("placeLabel", region.placeLabel)
                    put("latitude", latitude)
                    put("longitude", longitude)
                    put("distanceMeters", distance)
                    put("radiusMeters", region.radiusMeters)
                }.toString()
                val event = TriggerFiredEvent(
                    triggerId = region.triggerId,
                    firedAtMs = nowMs,
                    contextJson = contextJson
                )
                scheduledTriggerDao.updateLastFired(region.triggerId, firedAtMs = nowMs, nextFireAtMs = null)
                _firedEvents.emit(event)
                fired.add(event)
            }
        }
        return fired
    }

    suspend fun pollCurrentLocation(nowMs: Long = System.currentTimeMillis()): List<TriggerFiredEvent> {
        val coord = locationEngine.currentLocation() ?: return emptyList()
        return evaluateLocation(coord.latitude, coord.longitude, nowMs)
    }

    fun activeTriggerIds(): Set<String> = activeGeofences.keys.toSet()

    override fun firedEvents(): Flow<TriggerFiredEvent> = _firedEvents.asSharedFlow()

    companion object {
        const val PLUGIN_ID = "trigger_geofence"
        private const val DEFAULT_RADIUS_METERS = 150.0
    }
}
