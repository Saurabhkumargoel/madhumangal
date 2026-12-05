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

---

# Phase 5 Wave 3 (Final) — Split SettingsTab & Remaining Monoliths, Zero-Allowlist 400L Gate, Dynamic Bot & v2.0 README

**Branch:** `feature/p5-settings-and-finalize`

## 1. `SettingsTab.kt` Split (`app/src/main/java/com/madhumangal/ui/screens/settings/`, `package com.madhumangal.ui.screens`, each `<= 370L`)
- `SettingsTab.kt`: Root scrollable container (`LazyColumn`), version header with dynamic bot title, mode header, single-checkbox **Personalised Mode** toggle + 1-tap `AdaptationLog` baseline reset (`PersonalizerPlugin.revertAll()`), and dialog hosting.
- `SettingsGeneralSection.kt`: App & AI output language, tier mode selector (`SMART`/`ADVANCED`/`DEVELOPER`), inverse sort, calendar target, home screen & tab visibility, TTS speed, interruption noise gate, web search, log extension, recorder layout, default abort.
- `SettingsAudioSection.kt`: Sample rate, chunk length presets, overlap window, VAD skip silence, live transcribe, battery optimization exemption, and `Auto-Start on Boot` toggle (`updateAutoStartOnBoot`).
- `SettingsSttModelsSection.kt`: Live speech language, Google offline voice language pack shortcut, and only healthy/compiled STT models (`ModelCatalog.AVAILABLE_STT_MODELS` filtered against compiled plugin capabilities & `pluginHealthEntries`), with Vosk download/pause/resume/cancel/ZIP import.
- `SettingsAiAndLanSection.kt`: Gemini `3.5-flash-lite`/`3.8-flash` API key (Tink vault), LAN PC endpoint URL + bearer token (Tink vault) + live `/health` probe test, LLM route order summary, future Local-LLM plugin status (`Unavailable` until local weights runtime ships), HF token, custom system prompt & Google Account link.
- `SettingsStorageAndBackupSection.kt` (+ `SettingsStorageAndBackupDialogs.kt` if needed to keep `<= 370L`): SAF base folder picker, concrete subfolders, storage scan & media migration, audio cache usage, SAF JSON export with secret redaction (`SettingsExportHelper.exportToJson(prefs, includeSecrets = false)`), visual JSON import, and factory reset.
- `SettingsThemeAndAppearanceSection.kt`: Home tab themes, OLED dark gradient themes, Material You, Light mode, typography scale/weight, and Telegram-style custom theme creator dialog.
- `SettingsVoiceTrainingDialog.kt`: Custom Bot Name + acoustic wake alias studio (`VoiceTrainingStudioDialog`).
- `SettingsDevTierControls.kt`: Dev Mode `[Smt]/[Adv]/[Dev]` chips with Active Option Safeguard & Gesture Isolation, plus `AppTabReorderingCard`.
- `SettingsSharedComponents.kt`: Reusable cards, setting rows, segmented chip bars, `SettingsStickyHeader`, `SettingsSectionCard`, `CollapsibleSettingsSection`, `ModelDownloadControls`, and `openGoogleVoiceLanguageSettings`.
- Delete monolithic `app/src/main/java/com/madhumangal/ui/screens/SettingsTab.kt`.

## 2. Remaining `> 400L` File Splits (Zero-Allowlist Enforcement)
- `AiTab.kt` (858L) -> `ui/screens/AiTab.kt` + `ui/screens/ai/AiTabComponents.kt` (`package com.madhumangal.ui.screens`), replacing residual `"Echo AI"` UI strings with `userPreferences.customBotName`.
- `AiAskBottomSheet.kt` (461L) -> `ui/components/AiAskBottomSheet.kt` + `ui/components/AiAskBottomSheetComponents.kt`, replacing residual `"Echo AI"` UI strings with dynamic `userPreferences.customBotName`.
- `MadhuStudioDialog.kt` (509L) -> `ui/screens/MadhuStudioDialog.kt` + `ui/screens/MadhuStudioDialogForm.kt`.
- `RecorderTab.kt` (897L) -> `ui/screens/recorder/{RecorderTab,RecorderLiveAndAudioViews,RecorderDialogs}.kt` (`package com.madhumangal.ui.screens`).
- `TranscriptsTab.kt` (986L) -> `ui/screens/transcripts/{TranscriptsTab,TranscriptsMediaPlayers,TranscriptsSessionCards}.kt` (`package com.madhumangal.ui.screens`).
- `TinyAiProcessor.kt` (934L) -> `ai/{TinyAiProcessor,TinyAiLexicon,TinyAiShoppingExtractor,TinyAiQueryResponder}.kt` (`package com.madhumangal.ai`).
- `AppStorageManager.kt` (1229L) -> `util/{AppStorageManager,AppStorageFilesHelper,AppStorageSyncHelper,AppStorageExportHelper}.kt` (`package com.madhumangal.util`).
- `Theme.kt` (405L) -> `ui/theme/{Theme,AppThemeCatalog}.kt` (`package com.madhumangal.ui.theme`).
- `MadhuConversationalTest.kt` (478L) -> `bot/{MadhuConversationalTest,MadhuReminderAndTierTest}.kt`.

## 3. ViewModel, Static Gate & Docs
- Expose `resetPersonalizedAdaptations`, `updateAutoStartOnBoot`, `updateLanEndpointUrl`, `updateLanModelName`, `updateLanAuthToken`, `getLanAuthToken`, and `testLanHealth` on `MainViewModel` / delegates + `AppPluginEntryPoint.personalizerPlugin()`.
- Empty/remove `LEGACY_UI_ALLOWLIST` in `.agents/skills/android-verify/SKILL.md` so Gate `[1/7]` enforces `<= 400L` across **100%** of `.kt` files in `*/src/*` with zero warnings.
- Update `README.md` accurately for Madhumangal v2.0.
