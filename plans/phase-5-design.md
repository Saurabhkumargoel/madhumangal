# Phase 5 Wave 2A Design — Split MainScreen & Plugin/LAN Queue UI

**Branch:** `feature/p5-split-main-screen`

## 1. File Split Under `app/src/main/java/com/madhumangal/ui/screens/main/` (`package com.madhumangal.ui.screens`)
- `MainScreen.kt` (`<= 380L`): Thin root scaffold, tab router (`effectiveTab` helper eliminating duplicated tab wiring), sheet/dialog hosting (`PluginManagerSheet`, `SpeakerNamingSheet`, `PendingLanJobsSheet`, `AiAskBottomSheet`, `WhatsNewDialog`, `AbortSessionDialog`, `OnboardingSetupDialog`), and priority `BackHandler` (`selection -> dialogs/sheets -> search -> home -> 5s double-back exit`).
- `MainNavigationBar.kt` (`<= 380L`): Pure `resolveVisibleTabs(UserPreferences)`, `resolveDefaultHomeTab(UserPreferences)`, `resolveHomeContentTab(String)`, and adaptive `MainNavigationBar` (2-tab Smart mode vs ordered Advanced/Developer bar).
- `OnboardingSetupDialog.kt` (`<= 380L`): First-run wizard for language (`hi`, `en`, `hinglish`), assistant mode (`SMART`, `ADVANCED`, `DEVELOPER`), and STT model selection.
- `PluginManagerSheet.kt` (`<= 280L`): Modal bottom sheet listing all `PluginRegistry` plugins with live `healthCheck()` status badges (`Healthy` / `Degraded` / `Unavailable`), persisted enable/disable toggle (`disabledPluginIds`), and 1-tap buttons to open `SpeakerNamingSheet` and `PendingLanJobsSheet`.
- `PendingLanJobsSheet.kt` (`<= 250L`): Modal bottom sheet listing Room `PendingLlmJob` items mapped to `QUEUED`/`RUNNING`/`COMPLETED`/`FAILED` badges with a 1-tap `Flush Now` trigger (`LanSpoolerFlushWorker` + `processRecordBatchNow()`).
- Delete legacy monolithic `app/src/main/java/com/madhumangal/ui/screens/MainScreen.kt`.

## 2. State, Preferences & EntryPoints
- `UserPreferences.disabledPluginIds` + `PreferencesKeys.DISABLED_PLUGIN_IDS` + `PreferencesRepository.togglePluginEnabled(pluginId, enabled)`.
- `MainViewModelPluginDelegate` (`<= 200L`): Exposes `pluginHealthReport`, `pendingLanJobs`, `pendingLanJobCount`, `isFlushingLanJobs`, `speakerProfiles`, and executes `refreshPluginHealth()`, `togglePluginEnabled()`, `refreshPendingLanJobs()`, `flushPendingLanJobs()`, `renameSpeaker()`, and `mergeSpeakers()`.
- `ModeAndPersonalizationStrip` + `MainActivity`: Compact `Plugins` and `Outbox` trigger chips opening `PluginManagerSheet` / `PendingLanJobsSheet` from any tab.
