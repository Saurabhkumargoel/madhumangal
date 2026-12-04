package com.madhumangal.plugins.action.calendar

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import com.madhumangal.core.pluginapi.PluginCategory
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.automation.ActionExecutorPlugin
import com.madhumangal.core.pluginapi.automation.ActionRequest
import com.madhumangal.core.pluginapi.automation.ActionResult
import com.madhumangal.core.pluginapi.automation.CalendarConflictEvent
import com.madhumangal.core.pluginapi.automation.CalendarConflictProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

/** Abstraction over Android CalendarContract & permission checks for clean unit testing. */
interface CalendarQueryGateway {
    fun hasReadPermission(): Boolean
    fun hasWritePermission(): Boolean
    fun queryInstances(startMs: Long, endMs: Long): List<CalendarConflictEvent>
    fun findWritableCalendarId(): Long?
    fun insertEvent(
        calendarId: Long,
        title: String,
        description: String,
        startMs: Long,
        endMs: Long
    ): Long?
    fun launchInsertIntent(
        title: String,
        description: String,
        startMs: Long,
        endMs: Long,
        targetPackage: String?
    ): Boolean
}

internal class AndroidCalendarQueryGateway(
    private val context: Context
) : CalendarQueryGateway {

    override fun hasReadPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    override fun hasWritePermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    override fun queryInstances(startMs: Long, endMs: Long): List<CalendarConflictEvent> {
        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(builder, startMs)
        ContentUris.appendId(builder, endMs)
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END
        )
        val events = mutableListOf<CalendarConflictEvent>()
        context.contentResolver.query(
            builder.build(),
            projection,
            null,
            null,
            "${CalendarContract.Instances.BEGIN} ASC"
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
            val titleIdx = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
            val beginIdx = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
            val endIdx = cursor.getColumnIndex(CalendarContract.Instances.END)
            while (cursor.moveToNext()) {
                events.add(
                    CalendarConflictEvent(
                        eventId = if (idIdx >= 0) cursor.getLong(idIdx) else 0L,
                        title = if (titleIdx >= 0) cursor.getString(titleIdx).orEmpty() else "",
                        startMs = if (beginIdx >= 0) cursor.getLong(beginIdx) else 0L,
                        endMs = if (endIdx >= 0) cursor.getLong(endIdx) else 0L
                    )
                )
            }
        }
        return events
    }

    override fun findWritableCalendarId(): Long? {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.IS_PRIMARY
        )
        val selection = "${CalendarContract.Calendars.VISIBLE} = 1 AND " +
            "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ?"
        val selectionArgs = arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString())
        val sortOrder = "${CalendarContract.Calendars.IS_PRIMARY} DESC, ${CalendarContract.Calendars._ID} ASC"
        return context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            sortOrder
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idIdx = cursor.getColumnIndex(CalendarContract.Calendars._ID)
                if (idIdx >= 0) cursor.getLong(idIdx) else null
            } else {
                null
            }
        }
    }

    override fun insertEvent(
        calendarId: Long,
        title: String,
        description: String,
        startMs: Long,
        endMs: Long
    ): Long? {
        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calendarId)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DESCRIPTION, description)
            put(CalendarContract.Events.DTSTART, startMs)
            put(CalendarContract.Events.DTEND, endMs)
            put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
        }
        val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
        return uri?.lastPathSegment?.toLongOrNull()
    }

    override fun launchInsertIntent(
        title: String,
        description: String,
        startMs: Long,
        endMs: Long,
        targetPackage: String?
    ): Boolean {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.Events.DESCRIPTION, description)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!targetPackage.isNullOrBlank()) {
                setPackage(targetPackage)
            }
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            if (!targetPackage.isNullOrBlank()) {
                intent.setPackage(null)
                runCatching {
                    context.startActivity(intent)
                    true
                }.getOrDefault(false)
            } else {
                false
            }
        }
    }
}

/**
 * Calendar action & conflict provider plugin.
 * Supports silent ContentResolver inserts when WRITE_CALENDAR is granted and falls back
 * gracefully to ACTION_INSERT intents when permissions or writable calendars are absent.
 */
@Singleton
class CalendarActionPlugin internal constructor(
    private val gateway: CalendarQueryGateway
) : ActionExecutorPlugin, CalendarConflictProvider {

    @Inject
    constructor(@ApplicationContext context: Context) : this(AndroidCalendarQueryGateway(context))

    override val pluginId: String = PLUGIN_ID
    override val displayName: String = "Calendar & Reminders"
    override val category: PluginCategory = PluginCategory.ACTION
    override val supportedActionTypes: Set<String> = setOf(ACTION_CALENDAR_CREATE, ACTION_REMINDER_SET)

    override suspend fun healthCheck(): PluginHealth {
        return if (gateway.hasReadPermission() && gateway.hasWritePermission()) {
            PluginHealth.Healthy
        } else {
            PluginHealth.Degraded("Intent fallback active (WRITE_CALENDAR denied)")
        }
    }

    override suspend fun queryConflicts(
        startMs: Long,
        endMs: Long
    ): Result<List<CalendarConflictEvent>> = withContext(Dispatchers.IO) {
        if (!gateway.hasReadPermission()) {
            return@withContext Result.failure(SecurityException("READ_CALENDAR permission required"))
        }
        if (endMs < startMs) {
            return@withContext Result.failure(IllegalArgumentException("endMs must be >= startMs"))
        }
        runCatching { gateway.queryInstances(startMs, endMs) }
    }

    override suspend fun execute(request: ActionRequest): ActionResult = withContext(Dispatchers.IO) {
        if (request.actionType !in supportedActionTypes) {
            return@withContext ActionResult.Failed("Unsupported action type: ${request.actionType}")
        }
        val payload = runCatching { JSONObject(request.payloadJson) }.getOrElse { err ->
            return@withContext ActionResult.Failed("Invalid calendar payload JSON: ${err.message}")
        }
        val title = payload.optString("title").trim()
        if (title.isBlank()) {
            return@withContext ActionResult.Failed("Calendar event title is required")
        }
        val description = payload.optString("description").trim()
        val nowMs = System.currentTimeMillis()
        val startMs = payload.optLong("startMs", nowMs).takeIf { it > 0L } ?: nowMs
        val rawEndMs = payload.optLong("endMs", startMs + DEFAULT_DURATION_MS)
        val endMs = if (rawEndMs > startMs) rawEndMs else startMs + DEFAULT_DURATION_MS
        val targetPackage = payload.optString("targetPackage").trim().ifBlank { null }

        if (gateway.hasWritePermission()) {
            val calendarId = runCatching { gateway.findWritableCalendarId() }.getOrNull()
            if (calendarId != null) {
                val insertedId = runCatching {
                    gateway.insertEvent(calendarId, title, description, startMs, endMs)
                }.getOrNull()
                if (insertedId != null) {
                    return@withContext ActionResult.Executed(
                        externalRefId = insertedId.toString(),
                        summary = "Inserted calendar event '$title' (#$insertedId)"
                    )
                }
            }
        }

        val launched = gateway.launchInsertIntent(title, description, startMs, endMs, targetPackage)
        if (launched) {
            ActionResult.Executed(
                externalRefId = null,
                summary = "Launched calendar insert intent for '$title'"
            )
        } else {
            ActionResult.Failed("Unable to insert calendar event or launch calendar app")
        }
    }

    companion object {
        const val PLUGIN_ID = "action_calendar"
        const val ACTION_CALENDAR_CREATE = "CALENDAR_CREATE"
        const val ACTION_REMINDER_SET = "REMINDER_SET"
        private const val DEFAULT_DURATION_MS = 3_600_000L
    }
}
