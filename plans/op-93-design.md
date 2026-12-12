# Op 93 Design — Proactive Shizuku Permission, Same-Screen Capture, App Info Fallback & External Assistant Hide-Self

## Scope & Checklist
1. **Proactive Shizuku Permission at App Start (`ShizukuReflectionBridge.kt`, `ShizukuStartupPermissionCoordinator.kt`, `MainActivity.kt`):**
   - Reflection-safe `Shizuku` + `IShizukuService` bridge so all flavors (`normal`, `fdroid`, `beta`, `dev`, `shizuku`) compile cleanly without hard compile-time coupling.
   - Add `libs.shizuku.api` + `libs.shizuku.provider` in `app/build.gradle.kts` (100% MIT FOSS) + ProGuard keep rules + `<package android:name="moe.shizuku.privileged.api" />` in `AndroidManifest.xml` `<queries>` (zero `QUERY_ALL_PACKAGES`).
   - On `MainActivity.onCreate`, check once per cold start if Shizuku/Shizuku-Next/Porter binder is alive; request permission via `Shizuku.requestPermission()` ONLY when alive & ungranted; silent no-op if not found/not running.

2. **Same-Screen Translucent Screen Capture (`AndroidManifest.xml`, `ScreenCapturePermissionActivity.kt`, `ScreenScanCoordinator.kt`, `FloatingAssistBubbleService.kt`, `MadhumangalVoiceInteractionSessionService.kt`):**
   - Configure `ScreenCapturePermissionActivity` with `Theme.Translucent.NoTitleBar`, `android:taskAffinity=""`, `android:excludeFromRecents="true"`, `android:noHistory="true"`, `android:launchMode="singleInstance"`.
   - Remove all fallback paths that launch `MainActivity` on Screen Capture / Screen Record.

3. **Multi-Layer Restricted Screen Capture Fallback (`ScreenCaptureFallbackChain.kt`, `ScreenCaptureConsentStore.kt`, `ScreenScanOverlayService.kt`):**
   - Deterministic priority order:
     - (a) `VoiceInteractionSession.onHandleScreenshot(bitmap)` if non-null & non-blank;
     - (b) Shizuku `screencap -p` (shell UID, zero `AccessibilityService`) when Shizuku is alive & permitted;
     - (c) Same-screen translucent `MediaProjection` capture (only if (a) and (b) unavailable);
     - (d) Fuse bitmap OCR/QR with any non-empty `AssistStructure` text.

4. **Multi-Assistant Triggering & Hide-Self Lifecycle (`ExternalAssistantTriggerCoordinator.kt`, `VoiceAppLaunchHelper.kt`):**
   - Tier 1 (`ACTION_ASSIST`, `ACTION_VOICE_COMMAND`, `ACTION_SEND` `image/*`), Tier 2 (custom exported Activity slots), Tier 3 (Shizuku `cmd statusbar click-tile` / `am start -n` with strict shell metacharacter rejection).
   - Invoke `hideSelf()` strictly before launching target; stay hidden across `onHide()`/`onStop()` until triggered app closes or user re-invokes assistant.

5. **Verification:**
   - Pure-JVM JUnit4 tests: `ShizukuStartupPermissionCoordinatorTest.kt`, `ScreenCaptureFallbackChainTest.kt`, `ExternalAssistantTriggerCoordinatorTest.kt`.
   - Python checks: `check_fdroid_compliance.py`, `check_static_gates.py`, `unittest discover -s tools -p test_*.py`.
