# 🌸 Madhumangal (मधुमंगल) v2.0

> **Modular, Plug-and-Play Always-Listening Android Personal Memory & Proactive Autopilot**
> *Privacy-First • Offline Vosk STT & Speaker Diarization • Hybrid LAN PC / Gemini 3.5–3.8 Router*

[![Platform](https://img.shields.io/badge/Platform-Android_8.0+_(API_26--36)-3DDC84.svg?style=flat&logo=android)](https://www.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF.svg?style=flat&logo=kotlin)](https://kotlinlang.org/)
[![UI](https://img.shields.io/badge/UI-Jetpack_Compose_+_Material_You-4285F4.svg?style=flat&logo=jetpackcompose)](https://developer.android.com/jetpack/compose)
[![STT](https://img.shields.io/badge/STT-Vosk_Offline_+_Sherpa_Diarization-orange.svg?style=flat)](https://alphacephei.com/vosk/)
[![AI](https://img.shields.io/badge/AI-LAN_PC_/_Gemini_3.5--3.8-blue.svg?style=flat&logo=google)](https://ai.google.dev/)
[![License](https://img.shields.io/badge/License-GPL--3.0--or--later-green.svg)](LICENSE)

---

## 📖 Overview

**Madhumangal v2.0** is an autonomous, plug-and-play personal memory engine and conversational assistant for Android (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`). Engineered around a pure-JVM plugin kernel with Hilt multibindings, it captures continuous dual-bus audio (16 kHz live analysis + configurable disk ring buffer), transcribes Hindi/Hinglish/English offline, clusters speakers via on-device diarization embeddings, and routes intelligence across your local LAN PC server and Google Gemini 3.5–3.8.

---

## ✨ Core Capabilities

### 🎛️ 1. Three Operating Modes (`INTERRUPT` • `REPLY` • `RECORD`)
- **`INTERRUPT`:** Proactive autopilot for live conflict/contradiction checks and high-priority reminders, gated by speaker confidence floor (`0.75–0.95`), topic cooldown, and quiet hours.
- **`REPLY`:** Hands-free wake-word assistant (`customBotName` + user-trained acoustic wake aliases, zero hardcoded identity) with a 12–15s follow-up window and acoustic noise-gate interruption.
- **`RECORD`:** Passive continuous capture with deferred batch processing (`Process Now` or scheduled queue flush).

### 🧠 2. Single-Toggle Personalised Mode (`AdaptationLog`)
- One master **Personalised Mode** checkbox observes local behavioral signals (`BehaviorSignal`) and performs bounded daily parameter tuning (`noise_gate_db`, `conflict_confidence_floor`, `tts_speed`, quiet hours).
- Every delta is audited in Room `AdaptationLog` with a **1-tap baseline rollback** in Settings.

### 🎙️ 3. Offline Vosk STT & Speaker ID Diarization
- **100% Offline STT:** Alpha Cephei Vosk Hindi Small (45 MB), Vosk Hindi Large, and Indian English models alongside native Android SpeechRecognizer.
- **Speaker Diarization (`:plugins:diarization-sherpa`):** Embedding clustering (`SpeakerProfile`), voice-driven speaker naming (*"this is Priya"*), non-destructive cluster merges, and retroactive utterance reassignment in Room (schema v7).

### 🔀 4. Hybrid LLM Router (`LAN_PC` → `LOCAL_LLM` → `GEMINI_CLOUD`)
- **Priority #1 — LAN PC (`:plugins:llm-lan-spooler`):** OpenAI-compatible LAN inference server (`/health` & `/v1/models` probes, Tink-encrypted bearer token, durable Room `PendingLlmJob` outbox with WorkManager `UNMETERED` background flushing).
- **Priority #2 — Local LLM Slot:** Clean plugin contract ready for on-device GGUF/MediaPipe weights (`Unavailable` until installed).
- **Priority #3 — Cloud Gemini (`:plugins:llm-gemini`):** `gemini-3.5-flash-lite` (fast extraction/chat) and `gemini-3.8-flash` (deep synthesis) using header-based `x-goog-api-key` auth backed by Google Tink + Android Keystore.

### 🔒 5. Security, SAF Storage & Adaptive UI
- **Tink Keystore Vault (`:core:security`):** Encrypts Gemini API keys, Hugging Face tokens, and LAN bearer tokens; redacted automatically in SAF JSON exports.
- **UI Themes & Tiers:** Curated OLED dark gradients (`#0F141C` → `#07090E`), Material You dynamic color, crisp Light mode, and `Smart` / `Advanced` / `Developer` setting tiers.

---

## 🏛️ Modular Plugin Architecture

```text
Madhumangal
├── app/                          # Jetpack Compose UI, MainViewModel, Hilt composition root
├── core/
│   ├── plugin-api/               # Pure Kotlin contracts (SttPlugin, LlmProviderPlugin, ModePolicy, PersonalizerPlugin)
│   ├── kernel/                   # PluginRegistry & SharedFlow EventBus (depends only on :core:plugin-api)
│   ├── audio/                    # AudioRecord capture, DualAudioBus, DiskRingBufferWriter, EnergyVad
│   ├── database/                 # Room v7 (entities, DAOs, explicit migrations 1->7)
│   └── security/                 # Google Tink AEAD Keystore CredentialVault
└── plugins/
    ├── stt-vosk/                 # Offline Vosk STT plugin
    ├── stt-android/              # Android SpeechRecognizer plugin
    ├── diarization-sherpa/       # Speaker embedding clustering, merge & retroactive naming
    ├── voice-interrupter/        # Dynamic wake-word detector & voice speaker-naming parser
    ├── llm-lan-spooler/          # OpenAI-compatible LAN server + Room/WorkManager outbox
    ├── llm-gemini/               # Gemini 3.5-flash-lite / 3.8-flash provider
    ├── llm-router/               # Priority HybridLlmRouter
    ├── action-calendar/          # CalendarContract action executor
    ├── action-alarm/             # AlarmClock action executor
    ├── trigger-geofence/         # Contextual geofence/schedule triggers
    ├── mode-policies/            # INTERRUPT / REPLY / RECORD ModeEngine & LiveConflictInterrupter
    └── personalization/          # Personalised Mode BehaviorAdapter & AdaptationLog rollback
```

---

## 🚀 Building, Testing & Releases

### Prerequisites
- **JDK:** 17 (required for Gradle test workers / Robolectric)
- **Android SDK:** `compileSdk 36`, `targetSdk 36`, `minSdk 26`

### Local Commands
```bash
# Run all Android & pure-JVM kernel unit tests
./gradlew testDebugUnitTest :core:kernel:test --no-daemon

# Build Debug APK (auto-copied to .shared/Madhumangal_v*.apk)
./gradlew assembleDebug --no-daemon

# Build Multi-ABI Release APKs (arm64-v8a, armeabi-v7a, x86_64, x86, universal)
./gradlew :app:assembleRelease -PenableAbiSplits=true --no-daemon

# Run Python release/notification tooling tests
python -m unittest discover -s tools -p "test_*.py"
```

### Multi-ABI GitHub Releases & Versioning
- **Pre-Launch `0.x` Versioning:** Public app versions stay on `0.x` (`VERSION_CODE < 10000`, currently `0.1.0-alpha.1` / `101`) using deterministic `MAJOR*10000 + MINOR*100 + PATCH*10 + STAGE` until the `1.0.0` (`10000`) F-Droid launch. See [`docs/FDROID.md`](docs/FDROID.md).
- Tagging `vX.Y.Z` (or running `.github/workflows/release_apk.yml`) builds and attaches all **5 ABI-split APKs** (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`, `universal`), per-APK `.sha256` files, `SHA256SUMS.txt`, and auto-generated `RELEASE_NOTES.md`.

---

## 👥 Contributing & Conventions

- Branches: `feature/<desc>`, `bug/<desc>`, `hotfix/<desc>`, `chore/<desc>` (never commit directly to `main`).
- Quality Gates: 100% of `.kt` files `<= 400` lines, zero `runBlocking` in `src/main`, zero `fallbackToDestructiveMigration`, zero `?key=` query params, and dynamic bot identity everywhere.

## 📄 License

Licensed under the GNU General Public License v3.0 or later (`GPL-3.0-or-later`). See [`LICENSE`](LICENSE) and [`SUPPORT.md`](SUPPORT.md).
