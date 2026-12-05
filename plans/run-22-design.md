# Run 22 Design — Zero-Default Inspectable Telemetry Plugin & Self-Hosted F-Droid Repo

## Scope & Checklist
1. **Plugin API Contract (`:core:plugin-api`):**
   - Add `PluginCategory.TELEMETRY` to `MadhuPlugin.kt` (no exhaustive `when` blocks affected).
   - Keep `:core:kernel` untouched (automatic discovery via Hilt `@IntoSet`).

2. **Opt-In Local Telemetry Plugin (`:plugins:telemetry-optin` — 4 files, each `<= 320` lines):**
   - Register `:plugins:telemetry-optin` in `settings.gradle.kts` and `app/build.gradle.kts`.
   - `TelemetryConsentState.kt`:
     - `TelemetryConsentState` with 3 independent opt-in booleans all defaulting to `false`: `crashDiagnosticsEnabled`, `sttHealthEnabled`, `coarseUxCountsEnabled`.
     - `TelemetryPreferenceStore` interface + `SharedPrefsTelemetryPreferenceStore` (app-private `SharedPreferences`, never touching Android ID, IMEI, or account info).
     - Structured payload models (`CrashDiagnosticData`, `SttHealthData`, `CoarseUxCountData`).
   - `TelemetryPiiScrubber.kt`:
     - 7-day rotating ephemeral random UUID (`ROTATION_WINDOW_MS = 7 days`) persisted with epoch expiry; never generates/stores an ID when all consent toggles are off.
     - Pure-Kotlin sanitizer stripping file paths (`/storage/...`, `/data/...`, `C:\Users\...`), `content://`/`file://` URIs, emails, phone numbers, bearer/API tokens (`AIza...`, `hf_...`, `sk-...`, `Bearer ...`), and accidental transcript fields.
   - `LocalTelemetryBuffer.kt`:
     - Thread-safe bounded JSONL store (`max 200` events) under `filesDir/telemetry/events.jsonl`.
     - `exportInspectableJson()` (pretty-printed JSON with schema, consent state, ephemeral session metadata, count, and scrubbed events) and `eraseAll()` (1-tap complete wipe).
   - `OptInTelemetryPlugin.kt`:
     - Implements `MadhuPlugin` (`category = PluginCategory.TELEMETRY`), self-registers via Hilt `@Module @InstallIn(SingletonComponent::class)` `@IntoSet` in `TelemetryOptInModule`.
     - `healthCheck()` returns `PluginHealth.Degraded("Disabled (Opt-In)")` when all 3 toggles are off, `PluginHealth.Healthy` when any toggle is enabled.
     - Recording methods are strict no-ops when the corresponding consent toggle is `false`.

3. **In-App Transparency UI (`SettingsPrivacyTelemetrySection.kt <= 300L`, `SettingsTab.kt <= 380L`):**
   - Expose consent `StateFlow`, `eventCount`, toggle updaters, `inspectTelemetryJson()`, and `eraseLocalTelemetry()` on `MainViewModelPluginDelegate` and `MainViewModel`.
   - Add `SettingsPrivacyTelemetrySection.kt` with 3 independent OFF-by-default switches, 1-line included vs excluded explanation, **"Inspect Exact JSON"** modal dialog, **"Export / Share Report"** (FileProvider JSON share or scrubbed GitHub Issue pre-fill), and **"Erase Local Telemetry"** red-tinted button.
   - Wire into `SettingsTab.kt` keeping `SettingsTab.kt <= 380` lines.

4. **Self-Hosted F-Droid Repository (`.github/workflows/fdroid_repo.yml` & `docs/SELF_HOSTED_REPO.md`):**
   - Add `fdroid_repo.yml` (`workflow_dispatch` + `release: types: [published]`, `permissions: { contents: write }`): skips cleanly with clear notice if `FDROID_KEYSTORE_BASE64` secret is not configured; otherwise installs `fdroidserver`, fetches latest release APKs, stages `fastlane/metadata/android/`, runs `fdroid update --create-metadata`, and publishes `repo/` to `gh-pages`.
   - Add `docs/SELF_HOSTED_REPO.md` (`<= 90` lines) covering GitHub Pages setup, Neo Store / F-Droid / Obtainium setup, and one-time keystore creation.

5. **Verification & Integration:**
   - Add `TelemetryScrubberAndBufferTest.kt` (`@Test(timeout = 15_000)`) covering defaults, no-op when disabled, 7-day UUID rotation, PII scrubbing, 200-event cap, and `eraseAll()`.
   - Run Python unit tests, `check_static_gates.py` (7/7), `check_fdroid_compliance.py` (5/5), and Gradle `:plugins:telemetry-optin:testDebugUnitTest testCoreDebugUnitTest :core:kernel:test assembleCoreDebug --no-daemon`.
   - Merge cleanly to `main`, delete temporary branch, push `origin main`, and verify `Android CI` green.
