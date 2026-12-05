# Run 24 Design — Dual License (AGPL-3.0-or-later + Commercial) & Google Voice Live Mode Fix

## Scope & Checklist

### Part 1: Dual License (AGPL-3.0-or-later + Commercial License + Attribution) & Version Bump
1. **Canonical License & Dual-Licensing Docs:**
   - Replace root `LICENSE` with unmodified canonical FSF GNU Affero General Public License Version 3 (`AGPL-3.0-or-later`) for automatic GitHub SPDX detection (`AGPL-3.0`) and F-Droid eligibility.
   - Add `COMMERCIAL_LICENSE.md` (`<= 55` lines) stating free open-source terms under `AGPL-3.0-or-later` (with mandatory copyright and repository attribution to `https://github.com/Saurabhkumargoel/madhumangal`) and paid commercial licensing from Saurabh Kumar Goel for proprietary/closed-source deployments unable to comply with AGPL-3.0 source disclosure.
   - Add `CONTRIBUTING.md` (`<= 50` lines) stating contributions are accepted under `AGPL-3.0-or-later` and grant the maintainer rights to offer dual commercial licensing.
2. **Metadata, Docs & Compliance Tooling:**
   - Update `NOTICE`, `README.md`, `SUPPORT.md`, `docs/FDROID.md`, `fdroid/com.madhumangal.yml` (`License: AGPL-3.0-or-later`), `fastlane/metadata/android/*/full_description.txt`, and `SettingsSupportSection.kt` (`AGPL-3.0` badge).
   - Update `tools/check_fdroid_compliance.py` and `tools/test_fdroid_compliance.py` to enforce AGPL-3.0 `LICENSE`, `COMMERCIAL_LICENSE.md`, and `fdroid/com.madhumangal.yml` license consistency.
   - Bump `version.properties` to `VERSION_CODE=103` / `VERSION_NAME=0.1.0-alpha.3` and add `fastlane/metadata/android/en-US/changelogs/103.txt` (`<= 500` chars).

### Part 2: Fix Google Voice Live Mode on Android 14
1. **Exclusive Mic Arbitration (`LiveMicArbiter.kt` + `AudioRecordingService.kt`):**
   - Add pure-Kotlin `LiveMicArbiter` (`<= 120` lines) in `:core:audio`:
     - Returns `shouldCaptureAudioRecord = false`, `useExternalSpeechRecognizer = true` when live mode is active and `selectedSttModel == "google_speech"`, yielding the hardware mic exclusively to Android `SpeechRecognizer`.
     - Returns `shouldCaptureAudioRecord = true`, `useExternalSpeechRecognizer = false` for in-process engines (`vosk_*`) or `RECORD`-only archival without `SpeechRecognizer`.
   - Update `AudioRecordingService` to resolve `LiveMicArbiter` before creating/starting `AudioRecord`, track `AudioRecordingState.isAudioRecordCapturing`, and persist live-only `google_speech` transcripts directly on session finish/stop even when no `.wav` file exists.
2. **Stop Spurious Vosk Download Errors (`SttFallbackPolicy.kt` + `TranscriptionManager.kt` + `HindiHinglishSTTEngine.kt`):**
   - Add `SttFallbackPolicy` (`<= 120` lines) in `:core:audio`:
     - When `google_speech` finishes with blank transcript, allow offline Vosk fallback ONLY if `isVoskInstalled == true && hasAudioFile`.
     - When `!isVoskInstalled`, never invoke Vosk and never emit `"Vosk Hindi Small is not downloaded"`; surface the real Google Voice diagnostic (`activeGoogleError` or `"No speech recognized by Google Voice — check mic/internet or install offline Vosk in Settings"`).
     - Preserve `"Offline Vosk model not installed..."` error when `vosk_*` is explicitly selected and missing.
3. **Live Streaming Transcript Card on Home (`LiveTranscriptBus.kt`, `AndroidSpeechSttPlugin.kt`, `MainViewModel.kt`, `LiveTranscriptCard.kt`, `DumbHomeTab.kt`):**
   - Add `LiveTranscriptBus` (`StateFlow<LiveTranscriptState>`) in `:core:audio` tracking `isListening`, `committedText`, `partialText`, `engineBadge`, `errorText`, and `sessionId`.
   - Ensure `AndroidSpeechSttPlugin` sets `EXTRA_PARTIAL_RESULTS = true`, emits every `onPartialResults` and `onResults` into `LiveTranscriptBus`, updates orb/speech meters from `onRmsChanged` when `AudioRecord` is yielded, and gates mic-contention hints on `AudioRecordingState.isAudioRecordCapturing`.
   - Expose `liveTranscriptState` in `MainViewModel` -> `MainScreen` -> `DumbHomeTab` -> `LiveTranscriptCard` (auto-scrolling committed + streaming partial text, engine badge `Google Voice • Live` / `Vosk Offline • Live`, Error Red only on real errors).

### Verification
- `GoogleLiveSttAndFallbackTest.kt` (`@Test(timeout = 15_000)`): `LiveMicArbiter`, `SttFallbackPolicy`, and `LiveTranscriptBus` unit tests.
- Python unit tests (`test_*.py`), `check_static_gates.py` (7/7), `check_fdroid_compliance.py` (5/5).
- `.\gradlew.bat -q testCoreDebugUnitTest :core:kernel:test :shizuku-addon:testDebugUnitTest assembleCoreDebug --no-daemon`.
- Merge into `main`, push `origin main`, delete feature branch, verify green `Android CI`.
