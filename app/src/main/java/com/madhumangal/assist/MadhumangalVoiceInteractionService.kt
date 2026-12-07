package com.madhumangal.assist

import android.service.voice.VoiceInteractionService

/**
 * Android Digital Assistant entry point registered via BIND_VOICE_INTERACTION.
 * Allows Madhumangal to be selected as the system default assistant app.
 */
class MadhumangalVoiceInteractionService : VoiceInteractionService()
