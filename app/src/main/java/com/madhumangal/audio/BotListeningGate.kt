package com.madhumangal.audio

/**
 * Pure policy gate binding Bot microphone listening strictly to BOTH:
 * 1. Active Bot tab (`isBotTabActive == true`)
 * 2. Foreground resumed lifecycle (`isAppForegroundResumed == true`)
 *
 * Background/cross-tab Bot listening remains strictly off by default behind
 * the explicit `allowBackgroundBotListening` opt-in preference.
 */
data class BotListeningContext(
    val isBotTabActive: Boolean,
    val isAppForegroundResumed: Boolean,
    val allowBackgroundBotListening: Boolean = false
)

object BotListeningGate {

    fun shouldAllowBotMic(ctx: BotListeningContext): Boolean {
        if (ctx.allowBackgroundBotListening) return true
        return ctx.isBotTabActive && ctx.isAppForegroundResumed
    }

    fun shouldStopBotSession(
        ctx: BotListeningContext,
        isBotSessionActive: Boolean
    ): Boolean = isBotSessionActive && !shouldAllowBotMic(ctx)
}
