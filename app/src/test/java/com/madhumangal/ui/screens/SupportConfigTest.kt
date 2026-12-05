package com.madhumangal.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportConfigTest {

    @Test(timeout = 15_000)
    fun `default visibleChannels hides unconfigured UPI and Liberapay`() {
        val channels = SupportConfig.visibleChannels()
        val kinds = channels.map { it.kind }

        assertFalse(kinds.contains(SupportChannelKind.UPI))
        assertFalse(kinds.contains(SupportChannelKind.LIBERAPAY))
        assertTrue(kinds.contains(SupportChannelKind.GITHUB_SPONSORS))
        assertTrue(kinds.contains(SupportChannelKind.GITHUB_ISSUES))
        assertTrue(kinds.contains(SupportChannelKind.GITHUB_STAR))
    }

    @Test(timeout = 15_000)
    fun `visibleChannels surfaces UPI and Liberapay once configured`() {
        val channels = SupportConfig.visibleChannels(
            liberapayUrl = "https://liberapay.com/example",
            upiVpa = "example@upi"
        )
        val kinds = channels.map { it.kind }

        assertTrue(kinds.contains(SupportChannelKind.LIBERAPAY))
        assertTrue(kinds.contains(SupportChannelKind.UPI))
    }

    @Test(timeout = 15_000)
    fun `buildUpiPaymentUri returns null for blank VPA`() {
        assertNull(SupportConfig.buildUpiPaymentUri(""))
        assertNull(SupportConfig.buildUpiPaymentUri("   "))
    }

    @Test(timeout = 15_000)
    fun `buildUpiPaymentUri encodes parameters and optional amount cleanly`() {
        val withoutAmount = SupportConfig.buildUpiPaymentUri(
            vpa = "saurabh@okaxis",
            payeeName = "Saurabh Goel",
            note = "Madhumangal Support"
        )
        assertNotNull(withoutAmount)
        assertEquals(
            "upi://pay?pa=saurabh%40okaxis&pn=Saurabh%20Goel&tn=Madhumangal%20Support&cu=INR",
            withoutAmount
        )

        val withAmount = SupportConfig.buildUpiPaymentUri(
            vpa = "saurabh@okaxis",
            payeeName = "Saurabh Goel",
            note = "Coffee Support",
            amountInr = 101
        )
        assertEquals(
            "upi://pay?pa=saurabh%40okaxis&pn=Saurabh%20Goel&tn=Coffee%20Support&cu=INR&am=101",
            withAmount
        )
    }
}
