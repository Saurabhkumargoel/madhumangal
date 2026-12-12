# Madhumangal Shizuku Bridge (`:shizuku-addon`)

Standalone companion APK (`io.github.fossrevive.madhumangal.shizuku`, ~2–3 MB) providing opt-in Shizuku system integration while keeping the Core Madhumangal APK (`io.github.fossrevive.madhumangal`) 100% free of privileged binder dependencies.

## Architecture
- **Passive Health Monitor (`ShizukuHealthMonitor`):** Checks `Shizuku.pingBinder()` and permission passively (`Connected` / `Standby` / `Not Authorized`). Developer-Options-off and Shizuku-Next friendly; never auto-launches Shizuku UI or nags.
- **Strict Allowlist Policy (`ShizukuBridgePolicy`):** Pure-Kotlin command builder & validator permitting **zero** arbitrary shell execution:
  1. **Doze Immunity:** `dumpsys deviceidle whitelist +io.github.fossrevive.madhumangal` and `appops set io.github.fossrevive.madhumangal RUN_ANY_IN_BACKGROUND allow`.
  2. **Call & Banking Auto-Silence:** Classifies foreground packages (dialer, telecom, WhatsApp, Meet, Zoom, UPI/banking apps) and sends `com.madhumangal.action.SHIZUKU_SILENCE_SIGNAL` to Core to mute/switch to `RECORD`.
  3. **Deep Work App Freezer:** `pm suspend --user 0 <allowlisted_package>` and guaranteed `pm unsuspend --user 0 <package>` restore, blocking system, launcher, Settings, SystemUI, Shizuku, and Madhumangal packages.
- **Minimal UI (`ShizukuAddonMainActivity`):** Single-screen status card, 1-tap Authorize, Doze Immunity toggle, and Deep Work Freeze / Restore All controls.

## Security Model
- Zero `sh -c`, zero shell metacharacters (`;`, `&&`, `|`, backticks, `$()`, redirects), and zero internet/analytics permissions.
- Every command vector passes `ShizukuBridgePolicy.validateAllowlistedCommand(...)` before reaching the Shizuku binder.

## ShizuStore / `awesome-shizuku` Submission Checklist
- [x] Dedicated companion package ID (`io.github.fossrevive.madhumangal.shizuku`) with MIT-licensed `dev.rikka.shizuku:api` & `provider` (`13.1.5`).
- [x] `dependenciesInfo { includeInApk = false; includeInBundle = false }` for reproducible FOSS builds.
- [x] Signed release APK published on GitHub Releases as `Madhumangal-Shizuku-Bridge-<ver>.apk`.
- [ ] Submit PR to `awesome-shizuku` / ShizuStore index with APK release URL, screenshots, and allowlist summary.
