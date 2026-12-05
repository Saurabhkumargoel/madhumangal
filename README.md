# Madhumangal (मधुमंगल)

> **Offline-first Hindi, Hinglish & English voice assistant and personal memory app for Android.**
> Built around on-demand open-source Vosk speech recognition, three focused operating modes (`Interrupt`, `Reply`, `Record`), local-first storage, and optional LAN PC or bring-your-own-key (BYOK) Gemini AI.

[![Android CI](https://github.com/Saurabhkumargoel/madhumangal/actions/workflows/android_ci.yml/badge.svg?branch=main)](https://github.com/Saurabhkumargoel/madhumangal/actions/workflows/android_ci.yml)
[![Pre-release](https://img.shields.io/badge/Version-0.x_Pre--release-blue.svg)](version.properties)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF.svg?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Android](https://img.shields.io/badge/Android-API_26--36-3DDC84.svg?logo=android&logoColor=white)](https://www.android.com/)
[![Privacy](https://img.shields.io/badge/Privacy-Zero_Trackers-10B981.svg)](#privacy-pledge)

---

## Highlights

- **Three Operating Modes:**
  - **Interrupt:** Proactive conflict and reminder alerts with configurable confidence thresholds, topic cooldowns, and quiet hours.
  - **Reply:** Hands-free wake-word assistant with a custom bot name, voice acoustic alias training, and natural follow-up listening.
  - **Record:** Continuous background audio capture with deferred batch transcription and structured notes.
- **Offline Speech & Speaker ID:** Downloads open-source Alpha Cephei Vosk models (Hindi Small/Large, Indian English) on demand into app-private storage, alongside optional Android SpeechRecognizer and on-device speaker clustering.
- **Flexible AI Routing:** Routes intelligence to your own OpenAI-compatible LAN PC server first, with optional on-device local slots and BYOK Google Gemini cloud fallback.
- **Personalised Mode (Opt-In):** A single toggle that tunes sensitivity and response timing locally based on your usage, with one-tap reset in Settings.
- **Adaptive Android UI:** Curated dark OLED themes, Material You dynamic color, crisp Light mode, and `Smart` / `Advanced` / `Developer` setting tiers.

---

## How It Works (First-Start Setup)

1. **Install & Grant Permissions:** Install the APK and grant microphone (and optional notification/calendar) permissions when prompted.
2. **Choose Language & Mode:** Pick Hindi, Hinglish, or English and select `Interrupt`, `Reply`, or `Record` in the onboarding wizard.
3. **Download an Offline Voice Model:** Open **Settings → Speech Models** to download a Vosk offline model (about 45 MB for Hindi Small) — no model weights are bundled in the APK.
4. **Optional AI & Storage Setup:** Point to a local LAN inference server or add your own Gemini API key in Settings, and optionally pick a custom Storage Access Framework (SAF) folder for backups.

---

## Privacy Pledge

- **Local-First by Default:** Audio recordings, transcripts, notes, and speaker labels stay on your device.
- **Zero Trackers & Zero Ads:** No Google Play Services, Firebase, analytics SDKs, ad networks, or telemetry beacons.
- **Hardware-Backed Secret Storage:** API keys and LAN bearer tokens are encrypted with Android Keystore and Google Tink, and automatically redacted from settings exports.
- **Honest Optional Cloud:** Cloud inference runs only if you explicitly configure a Gemini API key or a LAN server endpoint.

---

## Install & Build

### Pre-built APKs
Download pre-release builds from [GitHub Releases](https://github.com/Saurabhkumargoel/madhumangal/releases) (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`, or `universal`) and verify checksums with `SHA256SUMS.txt`.

### Build from Source
**Prerequisites:** JDK 17 and Android SDK (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`).

```bash
# Run Android & pure-JVM kernel unit tests
./gradlew testDebugUnitTest :core:kernel:test --no-daemon

# Build Debug APK (copied to .shared/Madhumangal_v*.apk)
./gradlew assembleDebug --no-daemon

# Build Multi-ABI Release APKs
./gradlew :app:assembleRelease -PenableAbiSplits=true --no-daemon

# Run static quality & F-Droid compliance gates
python3 tools/check_static_gates.py
python3 tools/check_fdroid_compliance.py
```

Public builds remain on `0.x` (`VERSION_CODE < 10000`) until stable `1.0.0` readiness; see [docs/FDROID.md](docs/FDROID.md) for reproducible build details.

---

## Feedback & Bug Reports

Found a crash, UX friction, or have a feature idea? Open a structured report via [GitHub Issues](https://github.com/Saurabhkumargoel/madhumangal/issues/new/choose).

---

## License & Attribution

Madhumangal is dual-licensed under [`AGPL-3.0-or-later`](LICENSE) (free for personal, academic, community, F-Droid, Neo Store, and ShizuStore use) and an optional [`COMMERCIAL_LICENSE.md`](COMMERCIAL_LICENSE.md) for proprietary, closed-source, or non-AGPL commercial/SaaS deployments.

See [`LICENSE`](LICENSE), [`COMMERCIAL_LICENSE.md`](COMMERCIAL_LICENSE.md), [`CONTRIBUTING.md`](CONTRIBUTING.md), and [`NOTICE`](NOTICE) for required copyright and repository attribution notices (`https://github.com/Saurabhkumargoel/madhumangal`).

## Voluntary Support

Madhumangal has zero paywalls. If you would like to support development voluntarily, see [`SUPPORT.md`](SUPPORT.md).
