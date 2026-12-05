# Phase 11B Design — GitHub Actions CI & Multi-ABI APK Release Workflow

## Scope
Implement reproducible multi-ABI APK builds (all 4 Android ABIs + universal fallback), safe optional keystore signing with debug fallback, R8 keep rules, a stdlib Python release-notes/SHA-256 generator with unit tests, and automated CI + Release GitHub Actions workflows.

## Ownership & Guardrails
- Branch: `feature/github-actions-release`
- Touched paths only: `app/build.gradle.kts`, `app/proguard-rules.pro`, `tools/generate_release_notes.py`, `tools/test_release_notes.py`, `.github/workflows/android_ci.yml`, `.github/workflows/release_apk.yml`, `plans/release-ci-design.md`, `docs/postmortems/2026-12.md`.
- Untouched: `AGENTS.md`, `.agents/`, `settings.gradle.kts`, `:plugins:*`, Kotlin UI monoliths.

## Atomic Checklist
1. **`app/build.gradle.kts`:**
   - Property-gated `enableAbiSplits` (`false` default for local dev; `true` enables `arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86` + `isUniversalApk = true`).
   - Support `-PversionNameOverride=<ver>` overriding `defaultConfig.versionName`.
   - Optional release signing reading `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`; falls back cleanly to `signingConfigs.getByName("debug")` when unset or file missing.
   - Preserve `exportApkToShared` on `assembleDebug` when `enableAbiSplits == false`.
2. **`app/proguard-rules.pro`:**
   - Explicit keep rules for `com.madhumangal.**`, `org.vosk.**`, `com.sun.jna.**`, `com.google.crypto.tink.**`, Hilt (`dagger.hilt.**`, `javax.inject.**`, `@dagger.*`, `ViewModel`), Room (`RoomDatabase`, `@Entity`, `@Dao`, `Migration`), and `kotlinx.serialization` (`**$$serializer`, `Companion`, `KSerializer`).
3. **`tools/generate_release_notes.py` & `tools/test_release_notes.py`:**
   - Pure Python 3 stdlib CLI (`--tag`, `--apk-dir`, `--out-notes`, `--out-checksums`, optional `--custom-notes`, `--signed-mode`).
   - Computes SHA-256 for every `.apk` in `--apk-dir`, writes `SHA256SUMS.txt` + per-APK `<file>.sha256` sidecars.
   - Emits `RELEASE_NOTES.md` with version/signing badge, **"Which APK Should I Download?"** size table (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`, `universal`), git changelog since previous tag + `ReleaseNotes.kt` highlights, and SHA-256 verification commands.
   - Unit tests cover SHA-256 digests, sidecar files, non-colliding `x86`/`x86_64` ABI table matching, `ReleaseNotes.kt` highlight parsing, and git changelog fallback.
4. **`.github/workflows/android_ci.yml` & `.github/workflows/release_apk.yml`:**
   - CI: `push`/`pull_request` on `main` & `v2/autopilot`, JDK 17 Temurin, `./gradlew testDebugUnitTest :core:kernel:test`, Python `tools/test_*.py`, static gates, `./gradlew assembleDebug`, upload debug APK artifact (14d).
   - Release: tag `v*` + `workflow_dispatch` (`release_tag`, `prerelease`, `custom_notes`), `contents: write`, unit test gate, optional `ANDROID_KEYSTORE_BASE64` decode with debug fallback, `./gradlew :app:assembleRelease -PenableAbiSplits=true -PversionNameOverride=${TAG#v}`, normalize 5 APKs into `dist/`, generate release notes & checksums, upload `dist/*`, publish via `softprops/action-gh-release@v2`.
