package com.madhumangal.plugins.action.calendar

import android.provider.CalendarContract
import com.madhumangal.core.pluginapi.PluginHealth
import com.madhumangal.core.pluginapi.automation.ActionRequest
import com.madhumangal.core.pluginapi.automation.ActionResult
import com.madhumangal.core.pluginapi.automation.CalendarConflictEvent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.fakes.RoboCursor
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
class CalendarActionPluginTest {

    private class FakeCalendarGateway(
        var readGranted: Boolean = true,
        var writeGranted: Boolean = true,
        var writableCalendarId: Long? = 1L,
        var nextEventId: Long = 42L,
        var conflicts: List<CalendarConflictEvent> = emptyList(),
        var intentSuccess: Boolean = true
    ) : CalendarQueryGateway {
        var insertedCount = 0
        var intentLaunchedCount = 0
        var lastTargetPackage: String? = null

        override fun hasReadPermission(): Boolean = readGranted
        override fun hasWritePermission(): Boolean = writeGranted
        override fun queryInstances(startMs: Long, endMs: Long): List<CalendarConflictEvent> = conflicts
        override fun findWritableCalendarId(): Long? = writableCalendarId

        override fun insertEvent(
            calendarId: Long,
            title: String,
            description: String,
            startMs: Long,
            endMs: Long
        ): Long? {
            insertedCount++
            return nextEventId
        }

        override fun launchInsertIntent(
            title: String,
            description: String,
            startMs: Long,
            endMs: Long,
            targetPackage: String?
        ): Boolean {
            intentLaunchedCount++
            lastTargetPackage = targetPackage
            return intentSuccess
        }
    }

    @Test
    fun `queryConflicts fails with SecurityException when READ_CALENDAR denied`() = runTest {
        val plugin = CalendarActionPlugin(FakeCalendarGateway(readGranted = false))
        val result = plugin.queryConflicts(1000L, 2000L)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
    }

    @Test
    fun `queryConflicts returns overlapping events when READ_CALENDAR granted`() = runTest {
        val expected = listOf(CalendarConflictEvent(99L, "Team Sync", 1500L, 2500L))
        val plugin = CalendarActionPlugin(FakeCalendarGateway(readGranted = true, conflicts = expected))
        val result = plugin.queryConflicts(1000L, 3000L)
        assertTrue(result.isSuccess)
        assertEquals(expected, result.getOrNull())
    }

    @Test
    fun `execute inserts silently when WRITE_CALENDAR granted and writable calendar exists`() = runTest {
        val gateway = FakeCalendarGateway(writeGranted = true, writableCalendarId = 7L, nextEventId = 101L)
        val plugin = CalendarActionPlugin(gateway)

        val result = plugin.execute(
            ActionRequest(
                actionType = "CALENDAR_CREATE",
                payloadJson = """{"title":"Doctor Visit","description":"Clinic","startMs":10000,"endMs":13600}"""
            )
        )

        assertTrue(result is ActionResult.Executed)
        assertEquals("101", (result as ActionResult.Executed).externalRefId)
        assertEquals(1, gateway.insertedCount)
        assertEquals(0, gateway.intentLaunchedCount)
    }

    @Test
    fun `execute falls back to ACTION_INSERT intent when WRITE_CALENDAR denied`() = runTest {
        val gateway = FakeCalendarGateway(writeGranted = false)
        val plugin = CalendarActionPlugin(gateway)

        val result = plugin.execute(
            ActionRequest(
                actionType = "REMINDER_SET",
                payloadJson = """{"title":"Pay Rent","targetPackage":"com.google.android.calendar"}"""
            )
        )

        assertTrue(result is ActionResult.Executed)
        assertEquals(null, (result as ActionResult.Executed).externalRefId)
        assertEquals(0, gateway.insertedCount)
        assertEquals(1, gateway.intentLaunchedCount)
        assertEquals("com.google.android.calendar", gateway.lastTargetPackage)
    }

    @Test
    fun `healthCheck reflects calendar permissions`() = runTest {
        val healthyPlugin = CalendarActionPlugin(FakeCalendarGateway(readGranted = true, writeGranted = true))
        assertEquals(PluginHealth.Healthy, healthyPlugin.healthCheck())

        val degradedPlugin = CalendarActionPlugin(FakeCalendarGateway(readGranted = true, writeGranted = false))
        assertTrue(degradedPlugin.healthCheck() is PluginHealth.Degraded)
    }

    @Test
    fun `AndroidCalendarQueryGateway reads Instances cursor cleanly`() {
        val context = RuntimeEnvironment.getApplication()
        val shadowResolver: ShadowContentResolver = shadowOf(context.contentResolver)
        val cursor = RoboCursor().apply {
            setColumnNames(
                listOf(
                    CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END
                )
            )
            setResults(arrayOf(arrayOf<Any>(55L, "Standup", 10_000L, 11_800L)))
        }
        val queryUri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath("9000")
            .appendPath("12000")
            .build()
        shadowResolver.setCursor(queryUri, cursor)

        val gateway = AndroidCalendarQueryGateway(context)
        val events = gateway.queryInstances(9000L, 12000L)
        assertEquals(1, events.size)
        assertEquals(55L, events.first().eventId)
        assertEquals("Standup", events.first().title)
    }
}
