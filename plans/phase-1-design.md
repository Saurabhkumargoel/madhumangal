# Phase 1 Design Specification — Madhumangal v2.0 Foundation

**Branch:** `feature/phase-1-foundation`
**Status:** Step 1 — Spec Gate Approved Layout

## 1. Environment & Android SDK Gate
- `local.properties` points `sdk.dir` to `C:\Users\saura\AppData\Local\Android\Sdk`.
- `Sdk/licenses/android-sdk-license` is present and accepted (`24333f8a63b6825ea9c5514f83c2829b004d1fee`).
- `Sdk/build-tools/36.0.0` is installed.
- `Sdk/platforms/android-36` is **not yet present** on disk (`android-34` and `android-37.0` are installed); `sdkmanager.bat` is not present under `cmdline-tools/`. Because SDK licenses are already accepted and Gradle is not forced `--offline`, AGP `9.4.1` auto-downloads `platforms;android-36` on the first online Gradle build for `compileSdk = 36`. If building offline, install `Android SDK Platform 36` via Android Studio SDK Manager first.

---

## 2. Multi-Module Gradle Layout & Acyclic Dependency Graph

### Modules
- `:core:plugin-api` — Pure Kotlin JVM module (`org.jetbrains.kotlin.jvm`). Holds `MadhuPlugin`, `PluginHealth`, `SttPlugin`, `DiarizationPlugin`, `LlmProviderPlugin`, `ActionExecutorPlugin`, `ContextTriggerPlugin`, `PersonalizerPlugin`, `ModePolicy`, `EventBus`, and `CredentialVault`.
- `:core:kernel` — Pure Kotlin JVM module (`org.jetbrains.kotlin.jvm`). Depends **ONLY** on `:core:plugin-api`, `kotlinx-coroutines-core`, and `javax.inject:1`. Provides `PluginRegistry` (`@IntoSet` / `@IntoMap` multibinding consumer) and `SharedFlow`-backed `DefaultEventBus`.
- `:core:security` — Android library (`com.android.library`). Provides `TinkCredentialVault` (Android Keystore + Google Tink AEAD) + Hilt `SecurityModule`. Depends on `:core:plugin-api`.
- `:core:audio` — Android library (`com.android.library`). Provides Dual-Bus `PcmResampler` (Branch A forced 16,000 Hz mono 16-bit PCM; Branch B configurable archival rate), disk-backed streaming `AudioBufferManager` (incremental 2–5s chunk flush, zero 30-min RAM buffering), `VadFrameTracker` (true sample-offset `startMs`/`endMs` timestamps), `WavFileWriter`, and `AudioRecordingState`. Depends on `:core:plugin-api`.
- `:core:database` — Android library (`com.android.library`). Owns Room `AppDatabase` v6 with `exportSchema = true`, explicit `Migration(5, 6)`, all v5 entities/DAOs (`audio_segments`, `transcriptions`, `note_tasks`, `ai_chat_messages`), all 7 new v6 entities/DAOs, and Hilt `DatabaseModule`. Depends on `:core:plugin-api`.
- `:app` — Android application shell (`com.android.application`) with `@HiltAndroidApp`, Hilt kernel/plugin bindings, foreground service host (`START_STICKY` + opt-in `BOOT_COMPLETED`), clean Gemini client, and compatibility bridges for untouched legacy UI monoliths.

### Dependency Graph (Zero Cycles)
```text
:app ──▶ :core:kernel ──▶ :core:plugin-api
  │                             ▲
  ├──▶ :core:audio ─────────────┤
  ├──▶ :core:database ──────────┤
  └──▶ :core:security ──────────┘
```
**Invariants:**
1. Zero cyclic dependencies across any Gradle project.
2. `:core:kernel` depends exclusively on `:core:plugin-api` (zero Android/Room/Audio/UI dependencies).
3. `:core:audio`, `:core:database`, and `:core:security` never depend on `:core:kernel` or each other.

---

## 3. Dependency Versions & Build Baseline
- `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`, JDK 17 (`JavaVersion.VERSION_17`, `jvmTarget = "17"`).
- `rootProject.name = "Madhumangal"`, `applicationId = "com.madhumangal"`, `namespace = "com.madhumangal"`.
- `agp = "9.4.1"`, `kotlin = "2.2.10"`, `ksp = "2.3.6"`, `hilt = "2.60.1"` (AGP 9 compatible), `tink = "1.24.0"`, `room = "2.7.0"`, `coroutines = "1.8.0"`, `serializationJson = "1.8.0"`, `junit = "4.13.2"`, `robolectric = "4.14.1"`.
- Release build enables R8 (`isMinifyEnabled = true`) with accurate `com.madhumangal.**` rules in `app/proguard-rules.pro` (zero `GoodEcho` / `com.echo`).

---

## 4. Pure Kotlin Contracts (`:core:plugin-api`)
Package root: `com.madhumangal.core.pluginapi`

- `MadhuPlugin`: `pluginId: String`, `displayName: String`, `category: PluginCategory`, `suspend fun healthCheck(): PluginHealth` (`Healthy`, `Degraded`, `Unavailable`)
- `SttPlugin : MadhuPlugin`: `capability: SttCapability`, `supportedLanguages: Set<String>`, `suspend fun transcribeFile(...)`, `fun streamLive(...)`
- `DiarizationPlugin : MadhuPlugin`: `suspend fun diarize(...)`, `suspend fun matchSpeaker(...)`
- `LlmProviderPlugin : MadhuPlugin`: `route: LlmRoute` (`LAN_PC`, `LOCAL_LLM`, `GEMINI_CLOUD`), `priorityOrder: Int`, `suspend fun complete(request: LlmRequest): Result<LlmResponse>`
- `ActionExecutorPlugin : MadhuPlugin`: `supportedActionTypes: Set<String>`, `suspend fun execute(request: ActionRequest): ActionResult`
- `ContextTriggerPlugin : MadhuPlugin`: `supportedTypes: Set<TriggerType>`, `register`, `unregister`, `firedEvents()`
- `PersonalizerPlugin : MadhuPlugin`: `recordSignal`, `runDailyTuning`, `revertAll`
- `ModePolicy : MadhuPlugin`: `mode: OperatingMode` (`INTERRUPT`, `REPLY`, `RECORD`), `suspend fun evaluate(context: ModeEvaluationContext): ModeDecision`
- `EventBus` & `MadhuEvent` (`TranscriptCaptured`, `ModeChanged`, `ConflictDetected`, `LlmJobQueued`, `BehaviorObserved`, `TtsPlaybackState`)
- `CredentialVault`: `putSecret`, `getSecret`, `deleteSecret`, `hasSecret`

---

## 5. Room Database v5 -> v6 Migration Schema (`:core:database`)
- `AppDatabase`: `@Database(version = 6, exportSchema = true)`. `fallbackToDestructiveMigration()` **removed**. Exported JSON schemas stored under `core/database/schemas/`.
- **Preserved v5 Tables (exact DDL retained):** `audio_segments`, `transcriptions`, `note_tasks`, `ai_chat_messages`.
- **New v6 Tables added via `MIGRATION_5_6`:**
  1. `speaker_profiles` (`SpeakerProfile`)
  2. `transcript_utterances` (`TranscriptUtterance` — FK `segmentId` -> `audio_segments.id` CASCADE, indices on `segmentId`, `speakerId`, `absoluteTimestampMs`)
  3. `memory_facts` (`MemoryFact` — FK `utteranceId` -> `transcript_utterances.id` SET NULL, indices on `utteranceId`, `factKey`)
  4. `scheduled_triggers` (`ScheduledTrigger` — index on `nextFireAtMs`)
  5. `pending_llm_jobs` (`PendingLlmJob` — indices on `status`, `createdAtMs`)
  6. `behavior_signals` (`BehaviorSignal` — indices on `signalType`, `timestampMs`)
  7. `adaptation_logs` (`AdaptationLog` — index on `parameterKey`)

---

## 6. Disjoint File Ownership & Phase 1 Scope

| Agent | Exclusive Owned Files / Modules | Scope & Compatibility Bridge |
|---|---|---|
| `architect` | `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle/hilt_root`, `plans/phase-1-design.md`, `core/plugin-api/**`, `core/kernel/**`, `core/security/**`, `app/build.gradle.kts`, `app/proguard-rules.pro`, `app/src/main/java/com/madhumangal/MadhumangalApplication.kt`, `app/src/main/java/com/madhumangal/di/**`, `app/src/main/java/com/madhumangal/util/SettingsExportHelper.kt` | Multi-module wiring, `com.madhumangal` R8 rules, pure contracts, `PluginRegistry` + `DefaultEventBus`, Keystore/Tink `TinkCredentialVault`, strip secrets from SAF JSON backups by default. |
| `audio-voice` | `core/audio/**`, `app/src/main/java/com/madhumangal/audio/**`, `app/src/main/java/com/madhumangal/stt/**`, `app/src/main/AndroidManifest.xml` (only `BootReceiver` declaration) | Move PCM resampler / disk-streaming ring writer / WAV writer / VAD frame tracker / state into `:core:audio` with bridge aliases in `com.madhumangal.audio`; fix `AudioRecordingService` 8kHz->16kHz Dual-Bus split, eliminate `runBlocking`, cancel `serviceScope` in `onDestroy()`, `START_STICKY` + opt-in `BootReceiver`, remove broken `AndroidLocalSTTEngine`, replace regex JSON & `System.gc()` in `VoskSTTEngine` & `VoskLiveTranscriber`. Keep all touched files `<= 400 lines`. |
| `memory-automation` | `core/database/**`, `app/src/main/java/com/madhumangal/data/**`, `app/src/main/java/com/madhumangal/ai/GeminiApiService.kt`, `app/src/main/java/com/madhumangal/ui/viewmodel/MainViewModel.kt` (ONLY if delegating/removing line 1997 `gemini-1.5-flash` and keeping `MainViewModel.kt <= 400 lines` via viewmodel delegates so ALL other UI tabs stay untouched!) | Move Room `AppDatabase` + entities/DAOs to `:core:database` (retaining `com.madhumangal.data` entity/DAO package + v6 entities in `com.madhumangal.core.database.*`), add `Migration(5, 6)`, `exportSchema = true`; update `GeminiApiService` to `gemini-3.5-flash-lite` / `gemini-3.8-flash` + `x-goog-api-key` header; delegate secrets to `:core:security`; remove phantom unbacked STT/AI models from `ModelCatalog`; split `UserPreferences.kt` & `PreferencesRepository.kt` `<= 400 lines`. |
| `qa-verifier` | `core/*/src/test/**`, `app/src/test/**`, `docs/postmortems/2026-12.md`, `.agents/skills/android-verify/SKILL.md` verification run | Unit tests for Dual-Bus 16kHz resampler, disk ring writer, synthetic silence anti-hallucination, Room `Migration(5, 6)`, Tink vault, and `PluginRegistry` + `EventBus`; full `./gradlew testDebugUnitTest && ./gradlew assembleDebug`, APK check, and static gate ratchet verification. |

**Untouched Legacy UI Guarantee:** `SettingsTab.kt`, `DashboardTab.kt`, `AudioPlayerCard.kt`, `DumbHomeTab.kt`, `LogsTab.kt`, and `MainScreen.kt` remain untouched.
