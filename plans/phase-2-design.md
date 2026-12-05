# Phase 2 Design Specification — Plug-and-Play Capabilities, LAN Spooler & Dynamic Bot

**Branch:** `feature/phase-2-plugins`
**Status:** Step 1 — Spec Gate Approved Layout

## 1. New Plugin Modules & Acyclic Dependency Graph
Phase 2 introduces 9 isolated Android library plugin modules (`com.android.library`, `compileSdk = 36`, `minSdk = 26`, JDK 17, Hilt `@Module @InstallIn(SingletonComponent::class)` registering via `@IntoSet` into `Set<MadhuPlugin>`):

| Module | Package Root | Dependencies | Primary Plugin(s) |
|---|---|---|---|
| `:plugins:stt-vosk` | `com.madhumangal.plugins.stt.vosk` | `:core:plugin-api`, `:core:audio`, `vosk-android`, `jna`, Hilt | `VoskSttPlugin : SttPlugin` (single-thread mutex native actor, reused `Model`, `am && conf && graph`, `org.json.JSONObject`, `healthCheck()`) |
| `:plugins:stt-android` | `com.madhumangal.plugins.stt.android` | `:core:plugin-api`, `:core:audio`, Hilt | `AndroidSpeechSttPlugin : SttPlugin` (hybrid `SpeechRecognizer` with `ADDITIONAL_LANGUAGES`, `ENABLE_LANGUAGE_DETECTION`, `hi-IN`/`en-IN`/`hi-Latn`/`en-US`, `healthCheck()`) |
| `:plugins:voice-interrupter` | `com.madhumangal.plugins.voiceinterrupter` | `:core:plugin-api`, `:core:kernel`, Hilt | `DynamicVoiceInterrupterPlugin : VoiceInterrupterPlugin`, dynamic `[customBotName]` + aliases matcher (Unicode/Devanagari safe), 15s TTS-paused window, `>2500ms` dedupe, noise gate + 1200ms post-TTS grace period |
| `:plugins:action-calendar` | `com.madhumangal.plugins.action.calendar` | `:core:plugin-api`, Hilt | `CalendarActionPlugin : ActionExecutorPlugin, CalendarConflictProvider` (`queryConflicts`, silent `CalendarContract.Events` insert when `WRITE_CALENDAR` granted, `ACTION_INSERT` fallback) |
| `:plugins:action-alarm` | `com.madhumangal.plugins.action.alarm` | `:core:plugin-api`, `:core:database`, Hilt | `AlarmActionPlugin : ActionExecutorPlugin` (`AlarmManager` exact alarm with `canScheduleExactAlarms()` check + inexact/`AlarmClock` fallback + `ScheduledTrigger` persistence) |
| `:plugins:trigger-geofence` | `com.madhumangal.plugins.trigger.geofence` | `:core:plugin-api`, `:core:database`, Hilt | `GeofenceTriggerPlugin : ContextTriggerPlugin` (`LocationEngine` abstraction + native `LocationManager` proximity fallback + `ScheduledTrigger` persistence) |
| `:plugins:llm-gemini` | `com.madhumangal.plugins.llm.gemini` | `:core:plugin-api`, Hilt | `GeminiLlmPlugin : LlmProviderPlugin` (`gemini-3.5-flash-lite` fast, `gemini-3.8-flash` synthesis, `CredentialVault` + `x-goog-api-key` header) |
| `:plugins:llm-lan-spooler` | `com.madhumangal.plugins.llm.lan` | `:core:plugin-api`, `:core:database`, `work-runtime-ktx`, Hilt | `LanSpoolerLlmPlugin : LlmProviderPlugin` (`/v1/chat/completions`, `/health`, `/v1/models`, `NsdManager` mDNS discovery, `CredentialVault` bearer token, `PendingLlmJob` Room outbox + `WorkManager` Wi-Fi flush) |
| `:plugins:llm-router` | `com.madhumangal.plugins.llm.router` | `:core:plugin-api`, `:core:kernel`, `:core:database`, Hilt | `HybridLlmRouter` (`LAN_PC` -> healthy `LOCAL_LLM` -> `GEMINI_CLOUD`, enforcing `PrivacyTier.LAN_ONLY` strictly) |

**Dependency Invariant:** `:core:kernel` remains strictly dependent ONLY on `:core:plugin-api`. Zero cyclic dependencies between `:plugins:*` modules. `:app` depends on `:core:*` and `:plugins:*` and wires them cleanly with Hilt.

---

## 2. Network Security Policy (`network_security_config.xml`)
- `app/src/main/res/xml/network_security_config.xml` (referenced in `app/src/main/AndroidManifest.xml` via `android:networkSecurityConfig="@xml/network_security_config"`):
  - `<base-config cleartextTrafficPermitted="false" />` keeps ALL public internet traffic HTTPS-only.
  - `<domain-config cleartextTrafficPermitted="true">` permits loopback (`localhost`, `127.0.0.1`, `::1`, `10.0.2.2`) and mDNS `.local` hosts (`local` with `includeSubdomains="true"`).
- `app/src/debug/res/xml/network_security_config.xml`: permits cleartext for local debug LAN IP testing while Kotlin `LanEndpointValidator` inside `:plugins:llm-lan-spooler` strictly rejects cleartext `http://` unless the resolved host is RFC-1918 site-local (`10.x`, `172.16-31.x`, `192.168.x`), loopback, or `.local`.

---

## 3. Android 16 (API 36) Permissions & Graceful Runtime Fallbacks
Added cleanly to `app/src/main/AndroidManifest.xml`:
- `READ_CALENDAR`, `WRITE_CALENDAR` (conflict check + silent insert; falls back to `CalendarContract.ACTION_INSERT` Intent when denied)
- `SCHEDULE_EXACT_ALARM` (`canScheduleExactAlarms()` checked on API 31+; falls back to inexact `AlarmManager.set` / `AlarmClock` Intent)
- `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACCESS_BACKGROUND_LOCATION` (checked before registering proximity triggers; returns structured `Result.failure`/permission action without crashing)
- `CHANGE_WIFI_MULTICAST_STATE` (for optional `NsdManager` mDNS LAN discovery)

---

## 4. ProGuard / R8 Audit (`app/proguard-rules.pro`)
Explicit `-keep` rules added for:
- `org.vosk.**`, `com.sun.jna.**` (`-dontwarn org.vosk.**`, `-dontwarn com.sun.jna.**`)
- `com.google.crypto.tink.**`
- `@dagger.hilt.**`, `@dagger.Module`, `@dagger.hilt.InstallIn`, `@javax.inject.**`, and `com.madhumangal.plugins.**` implementing `MadhuPlugin`
- `kotlinx.serialization.**` & Room `Migration` classes

---

## 5. Additive Contracts in `:core:plugin-api`
- `VoiceContracts.kt`: `VoiceRuntimeConfigProvider`, `VoiceInterrupterPlugin`, `VoiceEvaluationInput`, `VoiceEvaluationResult`
- `LlmContracts.kt`: `PrivacyTier` (`STANDARD`, `LAN_ONLY`, `LOCAL_ONLY`), `LlmRequest.privacyTier`, `LlmRuntimeConfigProvider`
- `AutomationContracts.kt`: `CalendarConflictEvent`, `CalendarConflictProvider`

---

## 6. Disjoint File Ownership Table (Step 2 — Max 3 Parallel Subagents)

| Agent | Exclusive Owned Paths in Phase 2 | Key Deliverables |
|---|---|---|
| `architect` | `settings.gradle.kts`, `gradle/libs.versions.toml`, `core/plugin-api/**`, `plugins/*/build.gradle.kts`, `plugins/*/src/main/AndroidManifest.xml`, `app/build.gradle.kts`, `app/proguard-rules.pro`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/network_security_config.xml`, `app/src/debug/res/xml/network_security_config.xml`, `plans/phase-2-design.md` | Module setup, `:core:plugin-api` contracts, network security XML, API 36 manifest permissions, R8 keep rules |
| `audio-voice` | `plugins/stt-vosk/src/**`, `plugins/stt-android/src/**`, `plugins/voice-interrupter/src/**`, `app/src/main/java/com/madhumangal/audio/**`, `app/src/main/java/com/madhumangal/stt/**` | Vosk native-actor `SttPlugin`, Android hybrid `SttPlugin`, dynamic `[customBotName]` `VoiceInterrupterPlugin` (zero `"Madhu"` literals), Hilt `@IntoSet` bindings, wire `AudioRecordingService` & `TranscriptionManager` via `PluginRegistry` + `VoiceRuntimeConfigProvider` |
| `memory-automation` | `plugins/action-calendar/src/**`, `plugins/action-alarm/src/**`, `plugins/trigger-geofence/src/**`, `plugins/llm-gemini/src/**`, `plugins/llm-lan-spooler/src/**`, `plugins/llm-router/src/**`, `app/src/main/java/com/madhumangal/data/**`, `app/src/main/java/com/madhumangal/ai/GeminiApiService.kt`, `app/src/main/java/com/madhumangal/di/RuntimeConfigModule.kt` | Calendar/Alarm/Geofence plugins, Gemini 3.5/3.8 plugin, OpenAI LAN spooler + `NsdManager` + `PendingLlmJob` WorkManager flush, Hybrid Router (`LAN_ONLY` safe), `UserPreferences` LAN URL/route config + `RuntimeConfigModule` Hilt bindings |
| `qa-verifier` | `.agents/skills/android-verify/SKILL.md` (Gate `[7/7]`), `plugins/*/src/test/**`, `docs/postmortems/2026-12.md` | Gate `[7/7]` (zero hardcoded `"Madhu"` wake literals in `:plugins:voice-interrupter/src/main`), comprehensive plugin tests across all 9 plugin modules + loopback mock HTTP test, full `testDebugUnitTest`, `assembleDebug`, APK disk check, and 7/7 static gates |
