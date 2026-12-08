package com.madhumangal.audio

/**
 * Pure policy gate controlling Assistant listening across tabs and background lifecycle.
 *
 * Always-active multi-tab and background listening (`allowBackgroundBotListening == true`)
 * is enabled by default so the foreground audio service remains active across tab switches
 * and when the app moves to the background. Users can explicitly opt out in Settings
 * (`allowBackgroundBotListening = false`) to restrict listening to the active Bot tab
 * in the foreground.
 */
data class BotListeningContext(
    val isBotTabActive: Boolean,
    val isAppForegroundResumed: Boolean,
    val allowBackgroundBotListening: Boolean = true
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
