# Run 21 Design — Core vs Full Flavors, Smart Mode Default & 3-Step First-Start Wizard

## Scope & Checklist
1. **Gradle Distribution Flavors (`app/build.gradle.kts`, `AppConstants.kt`):**
   - Add `flavorDimensions += "distribution"` with `core` (`isDefault = true`, `DISTRIBUTION_FLAVOR = "core"`, `PRE_ENABLE_ALL_PLUGINS = false`) and `full` (`DISTRIBUTION_FLAVOR = "full"`, `PRE_ENABLE_ALL_PLUGINS = true`).
   - Keep identical `applicationId = "com.madhumangal"` across both flavors; differentiate via `BuildConfig.DISTRIBUTION_FLAVOR` and artifact filenames.
   - Keep `exportApkToShared` (`exportCoreApkToShared` / `exportFullApkToShared` / `exportApkToShared`) exporting `.shared/Madhumangal_v<ver>-<flavor>_<timestamp>.apk` for `assembleCoreDebug` & `assembleFullDebug`, and multi-ABI splits (`-PenableAbiSplits=true`) generating clean distinct APKs for both flavors.
   - Expose `DISTRIBUTION_FLAVOR` and `PRE_ENABLE_ALL_PLUGINS` on `AppConstants`.

2. **CI & Multi-Flavor Release Workflows + Release Notes Generator:**
   - Update `.github/workflows/android_ci.yml` to run `./gradlew testCoreDebugUnitTest :core:kernel:test assembleCoreDebug --no-daemon` and verify `.shared/Madhumangal_v*.apk`.
   - Update `.github/workflows/release_apk.yml` to build `:app:assembleCoreRelease :app:assembleFullRelease -PenableAbiSplits=true --no-daemon`, normalize 5 Core APKs (`Madhumangal-v<ver>-core-<abi>.apk`) and Full `arm64-v8a` + `universal` APKs (`Madhumangal-v<ver>-full-<abi>.apk`), and generate checksums/release notes via `tools/generate_release_notes.py`.
   - Update `tools/generate_release_notes.py` and `tools/test_release_notes.py` to categorize Core vs Full APKs cleanly in the download table.

3. **Smart Mode Default & 3-Step First-Launch Wizard:**
   - Ensure `UserPreferences` and `PreferencesRepository` default fresh installs to `SettingsMode.SMART` (2-tab UI: `Home` + `Settings`), with `isSettingsGeneralExpanded = true` in `MainViewModel` so `Smart | Advanced | Dev` mode switcher is 1 tap away in Settings.
   - Replace `OnboardingSetupDialog.kt` with `FirstLaunchWizardState.kt` + `FirstLaunchWizardDialog.kt` (`<= 360` lines) under `app/src/main/java/com/madhumangal/ui/screens/main/`:
     - **Step 1 (Language & Name):** Pick Hindi (`hi`) / English (`en`) / Hinglish (`hinglish`) + customize assistant wake name (defaults to `Madhumangal`).
     - **Step 2 (Open-Source Offline Voice Model):** Explain ~13 MB core APK + app-private Vosk download; 1-tap `Download Offline Model (~40 MB)` with live progress + Error Red retry on failure, plus `Skip (Use System STT)` option; never auto-download Sherpa/diarization models.
     - **Step 3 (Ready & Mode Pick):** Summary of Smart Mode (`Reply` / `Record` / `Interrupt`), optional microphone permission button, and `Start Using Madhumangal`.
   - Suppress `WhatsNewDialog` until `hasCompletedOnboarding == true` in `MainScreen.kt`.

4. **Version Bump & Tests:**
   - Bump `version.properties` to `VERSION_CODE=102`, `VERSION_NAME=0.1.0-alpha.2` (within Version-0 policy).
   - Add `fastlane/metadata/android/en-US/changelogs/102.txt` (`<= 500` chars) and `ReleaseNotes.kt` entry for `0.1.0-alpha.2`.
   - Add `FirstLaunchWizardStateTest.kt` (`@Test(timeout = 15_000)`) + update `tools/test_release_notes.py`.
   - Verify all Python tests, `check_static_gates.py` (7/7), `check_fdroid_compliance.py` (5/5), Gradle core debug tests/APK, and core+full release split APKs; merge to `main` and confirm green `Android CI`.
