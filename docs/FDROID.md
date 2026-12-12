# F-Droid Publishing & Reproducible Build Guide

Madhumangal (`io.github.fossrevive.madhumangal`) is prepared for F-Droid reproducible builds under `AGPL-3.0-or-later` (with optional [`COMMERCIAL_LICENSE.md`](../COMMERCIAL_LICENSE.md) for proprietary/non-AGPL commercial deployments).

## Versioning Policy (Pre-Launch `0.x` Lock)
- **Stay on `0.x` until F-Droid Launch:** All pre-launch builds MUST keep `VERSION_NAME` on `0.x.y` and `VERSION_CODE < 10000` (starting at `0.1.0-alpha.1` / `VERSION_CODE=101`) until the user explicitly requests publishing `1.0.0` to F-Droid. Do NOT bump to `1.0` or `2.0` automatically.
- **Deterministic Version Code Formula:** `MAJOR * 10000 + MINOR * 100 + PATCH * 10 + STAGE`:
  - `0.1.0-alpha.1` → `101`, `0.1.0-alpha.2` → `102`, `0.2.0-beta.1` → `201`
  - `1.0.0` (planned first F-Droid stable release) → `10000`
- **F-Droid Tag Filter:** `fdroid/io.github.fossrevive.madhumangal.yml` uses `UpdateCheckMode: Tags ^v[1-9]\d*\.\d+\.\d+$` and `AutoUpdateMode: Version v%v` so F-Droid automatically ignores all `v0.*` and `-alpha`/`-beta` tags until stable `v1.0.0` is pushed.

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
3. **Tag Stable Release:** When ready to publish, set `VERSION_CODE=10000` / `VERSION_NAME=1.0.0` in `version.properties`, add `fastlane/metadata/android/en-US/changelogs/10000.txt`, uncomment the `1.0.0` entry in `fdroid/io.github.fossrevive.madhumangal.yml`, and tag `v1.0.0`.
4. **Submit Recipe:** Copy `fdroid/io.github.fossrevive.madhumangal.yml` into a fork of `fdroid/fdroiddata` under `metadata/io.github.fossrevive.madhumangal.yml` and run `fdroid checkupdates` / `fdroid build -v io.github.fossrevive.madhumangal`.
