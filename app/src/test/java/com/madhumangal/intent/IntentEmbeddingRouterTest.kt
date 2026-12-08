package com.madhumangal.intent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IntentEmbeddingRouterTest {

    @Test
    fun `routes built-in plugin commands within cosine threshold`() {
        val router = IntentEmbeddingRouter(thresholdDistance = 0.45f)

        val alarmMatch = router.route("set an alarm")
        assertEquals(IntentTarget.ALARM, alarmMatch.target)
        assertTrue(alarmMatch.cosineDistance <= 0.01f)

        val scanMatch = router.route("scan qr code")
        assertEquals(IntentTarget.MODE_SCAN, scanMatch.target)

        assertEquals(IntentTarget.MODE_SCAN, router.route("read screen").target)
        assertEquals(IntentTarget.MODE_SCAN, router.route("screen padho").target)
        assertEquals(IntentTarget.MODE_SCAN, router.route("स्क्रीन पढ़ो").target)
    }

    @Test
    fun `routes configurable external webhooks with resolved URL`() {
        val router = IntentEmbeddingRouter(
            thresholdDistance = 0.45f,
            webhookConfig = WebhookConfig(
                agenticDbUrl = "http://192.168.1.10:8080/db",
                lanBridgeUrl = "http://192.168.1.20:9090/bridge"
            )
        )

        val dbMatch = router.route("save to agentic db")
        assertEquals(IntentTarget.WEBHOOK_AGENTIC_DB, dbMatch.target)
        assertEquals("http://192.168.1.10:8080/db", dbMatch.webhookUrl)

        val lanMatch = router.route("send to lan bridge")
        assertEquals(IntentTarget.WEBHOOK_LAN_BRIDGE, lanMatch.target)
        assertEquals("http://192.168.1.20:9090/bridge", lanMatch.webhookUrl)
    }

    @Test
    fun `falls back to LLM for unrelated queries`() {
        val router = IntentEmbeddingRouter(thresholdDistance = 0.35f)
        val match = router.route("explain quantum entanglement in simple terms")
        assertEquals(IntentTarget.LLM_FALLBACK, match.target)
    }

    @Test
    fun `scrubs phone numbers dates and names before opt-in export and reloads pack`() {
        val router = IntentEmbeddingRouter()
        val raw = "schedule meeting with John Doe on 12/08/2026 or call +1 555-234-5678"
        val scrubbed = IntentPackManager.scrubPii(raw)

        assertFalse(scrubbed.contains("John Doe"))
        assertFalse(scrubbed.contains("12/08/2026"))
        assertFalse(scrubbed.contains("555-234-5678"))
        assertTrue(scrubbed.contains("<NAME>"))
        assertTrue(scrubbed.contains("<DATE>"))
        assertTrue(scrubbed.contains("<PHONE>"))

        assertNull(IntentPackManager.exportOptInPack(listOf(raw to IntentTarget.CALENDAR), router, optInEnabled = false))

        val exported = IntentPackManager.exportOptInPack(
            listOf(raw to IntentTarget.CALENDAR),
            router,
            optInEnabled = true
        )
        assertNotNull(exported)

        val freshRouter = IntentEmbeddingRouter()
        val loadedCount = IntentPackManager.loadCommunityPack(exported!!, freshRouter)
        assertEquals(1, loadedCount)
    }
}
