package com.madhumangal.assist

import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

/**
 * Session service for system Digital Assistant invocations (power button / corner swipe).
 * Hosts an in-session VoiceInteractionSession UI overlay that works under Android 14+ BAL
 * restrictions without requiring SYSTEM_ALERT_WINDOW or background activity launches.
 */
class MadhumangalVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return MadhumangalVoiceInteractionSession(this)
    }
}
