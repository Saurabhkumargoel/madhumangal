# Run 23 Design — Standalone `:shizuku-addon` APK + Self-Learning Bot-Command Plugin + New Idea Settings

## Scope & Checklist

### Part 1: Independent `:shizuku-addon` Android Application Module (for ShizuStore)
1. **Gradle & Version Catalog Wiring:**
   - Add `shizuku = "13.1.5"` and `dev.rikka.shizuku:api` / `dev.rikka.shizuku:provider` (MIT-licensed, pure FOSS) to `gradle/libs.versions.toml`.
   - Include `:shizuku-addon` in `settings.gradle.kts`.
   - Create `shizuku-addon/build.gradle.kts` (`com.android.application`, `applicationId = "com.madhumangal.shizuku"`, `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`, `dependenciesInfo { includeInApk = false; includeInBundle = false }`, deterministic `version.properties` version, release signing parity with `:app`).
   - Create `shizuku-addon/src/main/AndroidManifest.xml` with `ShizukuProvider` (`android:multiprocess="false"`, `moe.shizuku.manager.permission.API_V23` / `rikka.shizuku.ShizukuProvider`), `<queries>` for `moe.shizuku.privileged.api` and `com.madhumangal`, and zero internet/analytics bloat.
2. **Kotlin Implementation (`<= 5` `.kt` files, each `<= 320` lines):**
   - `ShizukuBridgePolicy.kt`: Pure-Kotlin command builder & strict allowlist validator (zero arbitrary shell execution; rejects `;`, `&&`, `||`, `|`, backticks, `$()`, newlines, redirects, and invalid package characters):
     1. **Doze Immunity:** `dumpsys deviceidle whitelist +com.madhumangal` and `appops set com.madhumangal RUN_ANY_IN_BACKGROUND allow` (plus `-com.madhumangal` / `default` revoke).
     2. **Call & Banking Auto-Silence:** Classifies foreground package against curated call packages (`telecom`, `dialer`, `whatsapp`, `meet`, `zoom`, etc.) and banking/UPI packages (`gpay`, `phonepe`, `paytm`, `bhim`, `sbi`, `hdfc`, `icici`, `axis`, etc.) and signals Core (`com.madhumangal`) via explicit action intent `com.madhumangal.action.SHIZUKU_SILENCE_SIGNAL` (`RECORD` mode / mute signal) with no arbitrary shell.
     3. **Deep Work App Freezer:** `pm suspend --user 0 <allowlisted_package>` and guaranteed auto-restore `pm unsuspend --user 0 <package>`, strictly blocking system, launcher, Settings, SystemUI, Shizuku, and `com.madhumangal` packages.
   - `ShizukuHealthMonitor.kt`: Strictly passive `Shizuku.pingBinder()` + `Shizuku.checkSelfPermission()` + sticky binder/permission listeners (`Connected` / `Standby` / `Not Authorized`); Developer Options off & Shizuku-Next friendly; never auto-opens Shizuku UI or nags.
   - `ShizukuBridgeService.kt`: Executes strictly validated `ShizukuBridgePolicy` commands via `Shizuku.newProcess` (using reflection/guarded invocation or standard `rikka.shizuku.Shizuku` process helper), tracks suspended Deep Work packages in `SharedPreferences`, guarantees `unsuspendAllTracked()` restoration, and dispatches Core silence broadcasts when foreground app matches call/banking policy.
   - `ShizukuAddonMainActivity.kt`: Minimal Jetpack Compose status screen (`Connected / Standby / Not Authorized`, 1-tap `Authorize Shizuku`, Doze Immunity toggle, Deep Work Freeze/Restore controls with package allowlist chips).
3. **Docs & CI Wiring:**
   - Add `shizuku-addon/README.md` (`<= 80` lines) with architecture, allowlist security model, and `awesome-shizuku` / ShizuStore submission checklist.
   - Update `.github/workflows/android_ci.yml` to run `:shizuku-addon:testDebugUnitTest` and `:shizuku-addon:assembleDebug`.
   - Update `.github/workflows/release_apk.yml` to build `:shizuku-addon:assembleRelease` and export `dist/Madhumangal-Shizuku-Bridge-<ver>.apk`.

### Part 2: Self-Learning Voice-to-Bot Command Plugin (`:plugins:action-bot-bridge`)
1. **Gradle & DI Registration:**
   - Include `:plugins:action-bot-bridge` in `settings.gradle.kts` and `app/build.gradle.kts`.
   - Toggleable `ActionExecutorPlugin` (`pluginId = "action_bot_bridge"`) registered via Hilt `@IntoSet`.
   - **OFF by default in Core:** `PreferencesKeys` / `PreferencesRepository` defaults `disabledPluginIds` to include `"action_bot_bridge"` when `!AppConstants.PRE_ENABLE_ALL_PLUGINS`, and `BotBridgeConfigProvider` checks both `isEnabled()` and LAN endpoint readiness.
2. **Implementation:**
   - `BotCommandCatalog.kt`: Parses dynamic command registry JSON from LAN `GET http://<pc-ip>:9931/v1/commands` (matching `ag_drive_bridge.py` schema: `commands[].{command, aliases, args, description, voice_hints, requires_confirm}`) AND fallback Telegram `getMyCommands` JSON (`result[].{command, description}` or raw array), caches locally on disk/prefs so new commands are learned with zero app update, and matches spoken triggers (`"build status"`, `"stop after this task"`, `"new idea ..."`, aliases, command names) cleanly.
   - `BotBridgeActionPlugin.kt`: Implements `ActionExecutorPlugin` (`supportedActionTypes = setOf("BOT_COMMAND", "NEW_IDEA")`), dispatches safe commands via LAN `POST /v1/command` (or `/v1/ideas` for structured new-idea submissions) with `CredentialVault` `SecretAliases.LAN_PC_AUTH_TOKEN` bearer auth, spools offline commands cleanly into `PendingLlmJobDao` (`STATUS_QUEUED`), and returns `ActionResult.NeedsConfirmation` whenever `requiresConfirm == true` (e.g., `/kill`, `/discard`, `/promote`, `/pair_revoke`) unless `request.requiresConfirmation == false` after explicit confirmation or confirmed flag is passed.
   - `BotBridgeConfigProvider` interface + Hilt module (`BotBridgeModule`) wired in `:app`'s `RuntimeConfigModule`.

### Part 3: New Idea Settings (`SettingsIdeasSection.kt` & `UserPreferences`)
1. **Preferences Persistence (`UserPreferences.kt`, `PreferencesKeys.kt`, `PreferencesRepository.kt`, `MainViewModelPrefsDelegate.kt`, `MainViewModel.kt`):**
   - `ideaCaptureMode`: `OFF` / `EXPLICIT_VOICE_ONLY` (default) / `PASSIVE_AND_EXPLICIT`
   - `ideaStartingEngine`: `ANTIGRAVITY_LAN` (default) / `LOCAL_PC_LLM` / `DRAFT_ONLY`
   - `ideaTargetFolder`: `madhu/ideas/` (default) / `madhu/`
   - `ideaCreationGate`: `CONFIRM_FIRST` (default) / `SCAFFOLD_ONLY` / `FULL_AUTOPILOT`
   - `ideaGitPrivacy`: `LOCAL_GIT_ONLY` (default) / `PRIVATE_GITHUB_REPO`
2. **UI (`SettingsIdeasSection.kt <= 260` lines, `SettingsTab.kt <= 380` lines):**
   - Clean collapsible section with chip/option selectors for all 5 Idea settings, live LAN Bridge / Bot-Command plugin connection status badge (including 1-tap refresh/sync commands probe), and zero business logic inside Composables.

### Part 4: Verification & Integration
- `ShizukuBridgePolicyTest.kt` (`@Test(timeout = 15_000)`): allowlisted Doze/suspend/unsuspend commands, blocks shell injection (`;`, `&&`, `|`, backticks, `$()`, newlines), blocks system/launcher/Madhumangal suspension, detects call & banking packages.
- `BotCommandCatalogTest.kt` (`@Test(timeout = 15_000)`): dynamic JSON learning (`/v1/commands` + Telegram `getMyCommands` fallback), voice matching, and `requiresConfirm` safety guard on `/kill` and offline spooling.
- Run Python unit tests, `check_static_gates.py`, `check_fdroid_compliance.py`, and full Gradle test + APK builds.
- Merge cleanly to `main`, delete temporary branch locally and on `origin`, push `origin main`, and wait for `Android CI` on `main` to reach `conclusion == "success"`.
