# Run 17 Design — F-Droid Readiness & Voluntary Support Wiring

## Scope & Checklist
1. **License & Open-Source Hygiene:**
   - Replace root `LICENSE` with standard `GNU GENERAL PUBLIC LICENSE Version 3` (`GPL-3.0-or-later`).
   - Align `README.md` badge/footer and `NOTICE` with `GPL-3.0-or-later`.
2. **Deterministic Versioning & AGP Metadata (`version.properties` + `app/build.gradle.kts`):**
   - Create root `version.properties` (`VERSION_CODE=20002`, `VERSION_NAME=2.0.0-alpha.2`).
   - Update `app/build.gradle.kts` to load `VERSION_CODE` and `VERSION_NAME` deterministically from `version.properties`, supporting `-PversionCodeOverride` and `-PversionNameOverride` without `System.currentTimeMillis()` in `versionCode`.
   - Disable AGP dependency metadata block (`dependenciesInfo { includeInApk = false; includeInBundle = false }`).
   - Keep `exportApkToShared` producing `.shared/Madhumangal_v*.apk` cleanly.
3. **F-Droid Compliance Checker (`tools/check_fdroid_compliance.py` + `tools/test_fdroid_compliance.py`):**
   - Pure stdlib script checking root `LICENSE`, `includeInApk = false` / `includeInBundle = false`, no `System.currentTimeMillis()` for `versionCode`, valid `version.properties`, zero proprietary blobs (`gms`, `firebase`, `billingclient`, `facebook`, `appsflyer`, `adjust`, `mixpanel`), and Fastlane `en-US` metadata limits.
   - Wire into `.github/workflows/android_ci.yml`.
4. **Fastlane Storefront Metadata, Docs & F-Droid Recipe:**
   - Populate `fastlane/metadata/android/en-US/` (`title.txt`, `short_description.txt`, `full_description.txt`, `changelogs/20002.txt`).
   - Populate `fastlane/metadata/android/hi-IN/` (`title.txt`, `short_description.txt`, `full_description.txt`).
   - Add `docs/FDROID.md` (`<= 120` lines) and `fdroid/com.madhumangal.yml`.
5. **Voluntary Donate & Support Wiring:**
   - Add `.github/FUNDING.yml` (`github: [Saurabhkumargoel]` + commented slots) and root `SUPPORT.md` (`<= 60` lines).
   - Implement `SupportConfig.kt` (`<= 220` lines) with verified GitHub URLs, blank optional `LIBERAPAY_URL`/`UPI_VPA`, `buildUpiPaymentUri()`, and `visibleChannels()`.
   - Implement `SettingsSupportSection.kt` (`<= 220` lines) collapsible card with clipboard fallback for UPI and wire at bottom of `SettingsTab.kt` (`<= 380` lines).
   - Refine `.github/workflows/release_apk.yml` prerelease detection for `-alpha` / `-beta` tags.
6. **Verification & Integration:**
   - Add `SupportConfigTest.kt` and `tools/test_fdroid_compliance.py`.
   - Run Python tests, `check_static_gates.py`, `check_fdroid_compliance.py`, Gradle unit tests, debug APK, and multi-ABI release APK.
   - Record post-mortem, merge `feat/fdroid-and-donate` into `main` & `v2/autopilot`, push, and verify `Android CI` green.
