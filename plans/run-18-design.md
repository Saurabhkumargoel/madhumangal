# Run 18 Design — Reset Public Version to 0.x (v0.1.0-alpha.1) & Lock Version-0 Policy

## Scope & Checklist
1. **Reset `version.properties` & Fastlane Changelog:**
   - Set `VERSION_CODE=101` and `VERSION_NAME=0.1.0-alpha.1` in `version.properties` using formula `MAJOR*10000 + MINOR*100 + PATCH*10 + STAGE` (`0.1.0-alpha.1` = `101`, `1.0.0` F-Droid launch = `10000`).
   - Replace `fastlane/metadata/android/en-US/changelogs/20002.txt` with `101.txt` referencing `0.1.0-alpha.1` (`<= 500` chars).
2. **F-Droid Recipe (`fdroid/com.madhumangal.yml`):**
   - Set `UpdateCheckMode: Tags ^v[1-9]\d*\.\d+\.\d+$` and `AutoUpdateMode: Version` (`v%v`) so F-Droid ignores all `v0.*` and `-alpha`/`-beta` tags until stable `v1.0.0`.
   - Comment planned `1.0.0` (`versionCode: 10000`) F-Droid release entry while noting current development remains on `0.x`.
3. **Lock Version-0 Policy in Docs & Tooling:**
   - Add explicit **Versioning Policy** to `AGENTS.md` and `docs/FDROID.md`: keep `VERSION_NAME` on `0.x.y` (`VERSION_CODE < 10000`) until user explicitly requests publishing `1.0.0` to F-Droid; never auto-bump to `1.0` or `2.0`.
   - Update `README.md` (and `tools/test_fdroid_compliance.py` default test fixture if appropriate, plus verify `tools/check_fdroid_compliance.py`).
4. **Clean Up Stray `v2.0.0-alpha.*` Pre-Release Tags:**
   - Remove local and remote `v2.0.0-alpha.1` and `v2.0.0-alpha.2` tags.
   - Check `gh` CLI availability/auth for deleting GitHub Release pages and report accurately.
5. **Verify, Merge & Confirm Green CI:**
   - Run Python unit tests, `check_static_gates.py`, `check_fdroid_compliance.py`, Gradle unit tests + `assembleDebug`, and APK verification.
   - Append concise post-mortem to `docs/postmortems/2026-12.md`.
   - Commit on `chore/reset-version-0`, merge into `main` & `v2/autopilot`, push, and poll GitHub Actions `Android CI` on `main` to `success`.
