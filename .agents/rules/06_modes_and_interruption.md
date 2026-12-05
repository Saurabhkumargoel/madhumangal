---
trigger: model_decision
description: "Rules for INTERRUPT, REPLY, RECORD operating modes, live conflict interruption, dynamic bot wake window, and Personalised Mode"
---
# Operating Modes, Voice Interruption & Personalisation

1. **Pluggable `ModePolicy` Contract:** Implement `INTERRUPT`, `REPLY`, and `RECORD` strictly as swappable `ModePolicy` implementations consuming live transcripts, calendar/alarm context, and speaker metadata.
2. **`INTERRUPT` Mode:**
   - Executes automated calendar, alarm, and geofence actions seamlessly.
   - Enables proactive live conflict TTS interruption ONLY when conflict confidence `>= 0.80` AND subject passes a **10-minute per-topic cooldown**.
   - Enforce acoustic echo cancellation (AEC) / noise-gate gating plus a **1200 ms post-TTS speaker grace period** so the assistant never interrupts its own voice output.
3. **`REPLY` Mode:**
   - Runs 100% of `INTERRUPT` background memory indexing, action extraction, and trigger evaluation silently.
   - Speaks aloud ONLY when addressed via dynamic `[customBotName]` / trained wake aliases OR an explicitly user-registered reminder/category trigger.
4. **`RECORD` Mode:**
   - Low-power VAD capture + exact frame-timestamped STT + `SPEAKER_XXX` clustering only.
   - Zero unsolicited TTS chatter or wake-word responses.
   - Defers heavy LLM extraction and LAN spooling to Wi-Fi/charging batch windows (`WorkManager`).
5. **Multi-Turn Follow-Up Window:**
   - Guarantee a 15-second follow-up window whose countdown **pauses while TTS is actively speaking**.
   - Deduplicate consecutive identical utterances unless timestamp delta `> 2500 ms`.
   - Immediately close window on dismissal words (`बाय`, `बस`, `चुप`, `bye`, `stop`).
6. **`Personalised Mode`:**
   - Exposed as a single master toggle in primary UX.
   - Observes local `BehaviorSignal` events to perform bounded daily parameter tuning recorded in a reversible `AdaptationLog` with 1-tap full reset.
