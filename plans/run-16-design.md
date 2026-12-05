# Run 16 Design — Fix GitHub Actions CI Failure & Release v2.0.0-alpha.2

## Root Cause Diagnosis (Step 1)
- Inspected GitHub Actions REST API for runs `47497451461` (`main` @ `c605582`), `47497456165` (`v2/autopilot` @ `c605582`), `47488769038` (`v2/autopilot` @ `7c889c8`), `47488773942` (`main` @ `7c889c8`), and `47488779172` (`v2.0.0-alpha.1` @ `7c889c8`):
  1. `47497451461` & `47497456165` passed Steps 1-9 (Gradle unit tests & Python tests) and failed **Step 10 (`Run static quality gates`)** on Ubuntu CI because two Kotlin files modified in Run 15 exceeded the strict `<= 400` line ceiling under `wc -l`:
     - `app/src/main/java/com/madhumangal/ui/screens/settings/SettingsSharedComponents.kt` (`402` lines)
     - `plugins/stt-android/src/main/kotlin/com/madhumangal/plugins/stt/android/AndroidSpeechSttPlugin.kt` (`407` lines)
  2. Local Windows PowerShell gate in `.agents/skills/android-verify/SKILL.md` missed both violations because `Get-Content $f.FullName | Measure-Object -Line` in Windows PowerShell 5.1 ignores empty lines (reporting `390` and `377` instead of `402` and `407`).
  3. `47488779172` (`Multi-ABI Release APK` for `v2.0.0-alpha.1`) passed all 17 steps (`conclusion = success`), while `47488769038` hit a transient Step 8 failure on `7c889c8` when `main` and `v2/autopilot` ran duplicate simultaneous pushes (and `47488773942` on `main` @ `7c889c8` passed).

## Plan
1. **Refactor `SettingsSharedComponents.kt` (`402L` -> `<= 300L`):** Extract `ModelDownloadControls` and `ModelActionButtonsRow` into `SettingsModelDownloadControls.kt` (`package com.madhumangal.ui.screens`) with zero caller changes.
2. **Refactor `AndroidSpeechSttPlugin.kt` (`407L` -> `<= 365L`):** Extract `SpeechRecognizerErrorMapper.kt` (`package com.madhumangal.plugins.stt.android`) and delegate `AndroidSpeechSttPlugin.mapErrorCodeToName()` to it so all existing tests/callers work identically.
3. **Permanent Cross-Platform Static Gate Guard:**
   - Fix `.agents/skills/android-verify/SKILL.md` Section 4 to use `[System.IO.File]::ReadAllLines($f.FullName).Length` (exact total line count including blank lines).
   - Add `tools/check_static_gates.py` + `tools/test_static_gates.py` (with regression test proving blank lines are counted accurately toward the 400-line ceiling) and wire `python tools/check_static_gates.py` into `android_ci.yml` alongside the bash checks.
   - Deduplicate `android_ci.yml` push triggers to `main` (keeping `pull_request` on `main` and `v2/autopilot` and `concurrency` `cancel-in-progress: true`).
4. **Verify & Release:** Run local Gradle tests + debug APK + Python tests + static gates, update `docs/postmortems/2026-12.md`, merge into `main`, sync `v2/autopilot`, push `origin main`, confirm live `Android CI` `success`, then tag & push `v2.0.0-alpha.2` and confirm `Multi-ABI Release APK` `success`.
