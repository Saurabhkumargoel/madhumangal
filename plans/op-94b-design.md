# Op 94b Design — Try-First Opt-In Accessibility Fallback, Failure Toast & 4-State Shizuku Handler

## Scope & Checklist
1. **Opt-In `MadhuAccessibilityService` (`MadhuAccessibilityService.kt`, `madhu_accessibility_service_config.xml`, `AndroidManifest.xml`):**
   - Declared with `BIND_ACCESSIBILITY_SERVICE` (OFF by default until user explicitly enables it).
   - Supports reading active window text (`windows` + `rootInActiveWindow`) and API 30+ `takeScreenshot()`.

2. **Try-First Screen Capture Fallback Chain (`ScreenCaptureFallbackChain.kt`, `ScreenScanCoordinator.kt`, `ScreenScanOverlayService.kt`, `ScreenCapturePermissionActivity.kt`):**
   - Exact priority order:
     - (a) Without Accessibility first (`VoiceInteractionSession.onHandleScreenshot()` + `AssistStructure`);
     - (b) Opt-in `MadhuAccessibilityService` when permission granted & service active;
     - (c) Shizuku `screencap -p` when installed & granted;
     - (d) Same-screen translucent `MediaProjection` fallback (never opening `MainActivity`);
     - (e) Failure Toast (`"Could not read this screen automatically. Enable Madhu Accessibility permission to read protected screens."`) when scan fails & Accessibility is OFF, plus 1-tap `Settings.ACTION_ACCESSIBILITY_SETTINGS` buttons across `ScreenScanOverlayView`, `VoiceInteractionSessionOverlay`, `FloatingAssistBubbleViewBuilder`, and `ScreenScanFallbackActivity`.

3. **4-State Shizuku Availability Handler (`ShizukuAvailabilityResolver.kt`, `MainActivity.kt`, `ExternalAssistantTriggerCoordinator.kt`, `AdvancedSupportAboutHubScreen.kt`):**
   - Startup (`onAppStartup`): silently requests permission once when `INSTALLED_ALIVE_UNGRANTED` (or via sticky binder listener on `INSTALLED_STOPPED`); zero startup toasts when `NOT_INSTALLED`.
   - On-demand (`handleOnDemand`): runs immediately (`INSTALLED_ALIVE_GRANTED`), calls `Shizuku.requestPermission()` (`INSTALLED_ALIVE_UNGRANTED`), or displays clear Toasts for `INSTALLED_STOPPED` and `NOT_INSTALLED`.

4. **Verification:**
   - Pure-JVM JUnit4 tests: `MadhuAccessibilityFallbackTest.kt`, `ShizukuAvailabilityResolverTest.kt`.
   - Python checks: `check_fdroid_compliance.py`, `check_static_gates.py`, `unittest discover -s tools -p test_*.py`.
