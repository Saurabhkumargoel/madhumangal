# F-Droid Publishing & Reproducible Build Guide

Madhumangal (`com.madhumangal`) is prepared for F-Droid reproducible builds under `GPL-3.0-or-later`.

## Reproducible Build Guarantees
- **Deterministic Versioning:** `version.properties` sets `VERSION_CODE` and `VERSION_NAME`. `app/build.gradle.kts` reads these deterministically (no `System.currentTimeMillis()` in `versionCode`) and accepts `-PversionCodeOverride` / `-PversionNameOverride` in CI.
- **No AGP Dependency Metadata Block:** `app/build.gradle.kts` sets `dependenciesInfo { includeInApk = false; includeInBundle = false }` so Google's encrypted dependency signing block is omitted.
- **100% FOSS Dependencies:** Verified via `tools/check_fdroid_compliance.py` in CI (zero GMS, Firebase, Billing, Facebook, or analytics SDKs).
- **AntiFeatures (`NonFreeNet`):** Documented honestly for optional user-configured Gemini Cloud BYOK inference; offline Vosk STT, Room storage, and LAN PC inference require zero cloud services.

## Local Compliance Verification
```bash
python3 tools/check_fdroid_compliance.py
python3 -m unittest discover -s tools -p "test_*.py" -v
./gradlew :app:assembleRelease -PenableAbiSplits=true --no-daemon
```

## Maintainer Checklist Before `fdroiddata` Merge Request
1. **Permanent Release Keystore:** Generate and back up a long-term upload/release keystore outside git; configure GitHub Secrets (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEYSTORE_ALIAS`, `ANDROID_KEY_PASSWORD`) so all releases share one signing certificate.
2. **Storefront Assets:** Add 512x512 PNG icon (`fastlane/metadata/android/en-US/images/icon.png`) and at least 2 screenshots (`fastlane/metadata/android/en-US/images/phoneScreenshots/*.png`).
3. **Tag Stable Release:** Tag `v2.0.0` (updating `version.properties` and `fastlane/metadata/android/en-US/changelogs/<VERSION_CODE>.txt` first).
4. **Submit Recipe:** Copy `fdroid/com.madhumangal.yml` into a fork of `fdroid/fdroiddata` under `metadata/com.madhumangal.yml` and run `fdroid checkupdates` / `fdroid build -v com.madhumangal`.
