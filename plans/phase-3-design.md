# Phase 3 Design Specification — Modes, Conflict Interrupter, Personalised Mode & Logs UX

**Branch:** `feature/phase-3-modes-and-ux`
**Status:** Step 1 — Spec Gate Approved Layout

## 1. New Plugin Modules & Dependency Graph
Phase 3 adds two isolated plugin modules (`com.android.library`, `compileSdk = 36`, `minSdk = 26`, JDK 17, Hilt `@IntoSet`):

| Module | Package Root | Dependencies | Responsibilities |
|---|---|---|---|
| `:plugins:mode-policies` | `com.madhumangal.plugins.mode` | `:core:plugin-api`, `:core:kernel`, `:core:database`, `:core:audio`, `:plugins:llm-router`, `work-runtime-ktx`, Hilt | `InterruptModePolicy`, `ReplyModePolicy`, `RecordModePolicy`, `ModeEngine`, `ClaimConflictAnalyzer`, `LiveConflictInterrupter`, `ModeBackgroundCoordinator`, `RecordBatchFlushWorker` |
| `:plugins:personalization` | `com.madhumangal.plugins.personalization` | `:core:plugin-api`, `:core:kernel`, `:core:database`, Hilt | `PersonalizedBehaviorPlugin` (`PersonalizerPlugin` implementing `BehaviorSignal` recording, bounded daily `BehaviorAdapter`, and reversible `AdaptationLog` rollback) |

**Dependency Invariant:** `:core:kernel` remains dependent exclusively on `:core:plugin-api`. Zero dependency cycles across `:plugins:*` modules. `:app` depends on `:plugins:mode-policies` and `:plugins:personalization` cleanly via Hilt.

---

## 2. Additive `:core:plugin-api` Contracts & `EventBus` Wiring

```text
AudioRecordingService / TranscriptionManager
   └─▶ EventBus.publish(MadhuEvent.TranscriptCaptured / TtsPlaybackState)
          ▼
      ModeEngine (inside :plugins:mode-policies)
        ├─ INTERRUPT -> ClaimConflictAnalyzer + LiveConflictInterrupter
        │     ├─ queries CalendarConflictProvider.queryConflicts (<500ms) + MemoryFactDao
        │     ├─ enforces confidence >= 0.80, 10-min cooldown, noise gate + 1200ms TTS grace
        │     └─ emits ModeSpeechDirective + ConflictDetected on EventBus; runs ModeBackgroundDispatcher
        ├─ REPLY     -> DynamicVoiceInterrupterPlugin (dynamic [customBotName] + aliases)
        │     │         OR explicit reminder/category trigger (isInterruptAllowed = true)
        │     └─ runs ModeBackgroundDispatcher silently; emits ModeSpeechDirective only on match
        └─ RECORD    -> Zero TTS/wake speech; timestamps & archives only;
                        ModeBackgroundDispatcher enqueues WorkManager Wi-Fi+Charging batch worker
```

### Contracts Added to `:core:plugin-api`
- `ModeContracts.kt`: `RegisteredReminderTrigger(id, keywordOrCategory, isInterruptAllowed)` + `ModeRuntimeConfigProvider` (`currentOperatingMode()`, `isPersonalizedModeEnabled()`, `registeredReminderTriggers()`, `batchFlushIntervalMinutes()`).
- `EventContracts.kt`: `ModeSpeechDirective(val text: String, val topicKey: String, val isConflictAlert: Boolean, override val timestampMs: Long)`.
- `AutomationContracts.kt`: `PersonalizationSettingsSnapshot` (`noiseGateDb`, `conflictConfidenceFloor`, `ttsSpeed`, `preferredLanguage`, `quietHoursStartHour`, `quietHoursEndHour`) + `PersonalizationPreferencesStore` (`readSnapshot()`, `applyAdaptedSnapshot(...)`, `resetToBaseline()`).
- Inside `:plugins:mode-policies`: `ModeBackgroundDispatcher` interface cleanly decouples `ModeEngine` (`audio-voice`) from `ModeBackgroundCoordinator` (`memory-automation`).

---

## 3. `LogsTab.kt` Modular Split & Allowlist Removal
- Delete `app/src/main/java/com/madhumangal/ui/screens/LogsTab.kt` (1,227 lines) and replace with thin `<= 400`-line files under `app/src/main/java/com/madhumangal/ui/screens/logs/`:
  - `LogsSessionClustering.kt`: `LogSessionSeries`, `parseLogFileTimestamp`, `groupLogFilesByTimeGap`, `resolveLogShareTarget`, `formatPaginationSummary`
  - `LogsFileSharingHelper.kt`: `FileProvider` single/multi-file sharing (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`), zero binder `EXTRA_TEXT` >1MB dumps
  - `LogsDialogsAndCards.kt`: `ClearLogsConfirmDialog`, `DeleteLogFilesConfirmDialog`, `LogSessionFilesPanel`, `SessionDividerRow`, `LogItemRow`
  - `LogsTab.kt` (package `com.madhumangal.ui.screens`, path `.../ui/screens/logs/LogsTab.kt`): thin stateful shell (`<= 300 lines`) preserving `MainScreen.kt` signature (`LogsTab(...)`) with **Current / Live** bottom-left Share FAB (`Live (N)` vs `Selected (N)`) and **`Page X of Y • N of M files`** counter
- Remove `LogsTab.kt` from `LEGACY_UI_ALLOWLIST` / `$allowlist` in `.agents/skills/android-verify/SKILL.md`.
- Add `ModeAndPersonalizationStrip.kt` (`<= 220 lines`) in `app/src/main/java/com/madhumangal/ui/components/` wired cleanly in `MainActivity.kt` (`<= 140 lines`) without inflating grandfathered UI monoliths.

---

## 4. Desktop Build Completion Notifier (`tools/`)
- Strictly excluded from Android APKs (`tools/` sits outside Gradle modules and `app/`).
- `tools/notify.env.example`: template documenting `.shared/notify.env` variables (`AG_TG_BOT_TOKEN`, `AG_TG_CHAT_ID`, `AG_GCAL_CREDENTIALS_JSON`, `AG_GCAL_CALENDAR_ID`, `AG_SMTP_HOST`, `AG_SMTP_PORT`, `AG_SMTP_USER`, `AG_SMTP_PASS`, `AG_SMTP_TO`).
- `tools/notify_build.py`: stdlib Python 3 (+ optional Google API client / `urllib` OAuth/JWT fallback) reading `.shared/notify.env`, maintaining `.shared/last_notify_state.json`, sending Telegram/Email/Google Calendar notifications, and strictly verifying `extendedProperties.private["createdBy"] == "antigravity-notifier"` before revoking any prior Calendar event (never deleting user-owned events).
- `tools/test_notify_build.py`: `unittest` suite verifying Calendar revocation safety and secret-free env handling.
- Documented as an optional post-verification hook in `.agents/skills/android-verify/SKILL.md`.

---

## 5. Disjoint File Ownership Table (Step 2 — 3 Parallel Subagents)

| Agent | Exclusive Owned Paths in Phase 3 | Key Deliverables |
|---|---|---|
| `audio-voice` | `plugins/mode-policies/src/main/kotlin/com/madhumangal/plugins/mode/{ClaimConflictAnalyzer.kt, LiveConflictInterrupter.kt, ModePoliciesImpl.kt, ModeEngine.kt}`, `plugins/voice-interrupter/**`, `app/src/main/java/com/madhumangal/audio/**`, `app/src/main/java/com/madhumangal/stt/**` | `<500ms` conflict analyzer + interrupter (`>= 0.80`, 10-min cooldown, 1200ms post-TTS grace), 3 `ModePolicy` classes, `ModeEngine` EventBus integration wired live into `AudioRecordingService` & `TranscriptionManager` |
| `memory-automation` | `plugins/mode-policies/src/main/kotlin/com/madhumangal/plugins/mode/{ModeBackgroundCoordinator.kt, RecordBatchFlushWorker.kt, ModePoliciesModule.kt}`, `plugins/personalization/src/**`, `app/src/main/java/com/madhumangal/data/**`, `app/src/main/java/com/madhumangal/di/RuntimeConfigModule.kt`, `tools/{notify_build.py, notify.env.example}` | Mode background/WorkManager batch coordinator (`RECORD` Wi-Fi + charging + manual flush), `:plugins:personalization` (`BehaviorSignal` + daily bounded tuning + `AdaptationLog` rollback), `UserPreferences` (`operatingMode`, `isPersonalizedModeEnabled`, etc.), `RuntimeConfigModule` bindings, desktop build notifier |
| `ui-compose` | `app/src/main/java/com/madhumangal/ui/screens/LogsTab.kt` (delete), `app/src/main/java/com/madhumangal/ui/screens/logs/**`, `app/src/main/java/com/madhumangal/ui/components/ModeAndPersonalizationStrip.kt`, `app/src/main/java/com/madhumangal/ui/viewmodel/{MainViewModel.kt, MainViewModelPrefsDelegate.kt}`, `app/src/main/java/com/madhumangal/MainActivity.kt` | `LogsTab` modular split (`<= 400` lines/file), `Current / Live` share button + `Live`/`Selected` badge, `X of Y files` pagination summary, `ModeAndPersonalizationStrip` wired in `MainActivity.kt` + `MainViewModel` |
| `qa-verifier` | `.agents/skills/android-verify/SKILL.md` (remove `LogsTab.kt` allowlist + document `tools/notify_build.py`), `plugins/mode-policies/src/test/**`, `plugins/personalization/src/test/**`, `app/src/test/**/LogsTabUXTest.kt`, `tools/test_notify_build.py`, `docs/postmortems/2026-12.md` | Full test suites, `.\gradlew.bat testDebugUnitTest :core:kernel:test`, `python -m unittest tools/test_notify_build.py`, `assembleDebug`, APK check, all 7/7 static gates green |
