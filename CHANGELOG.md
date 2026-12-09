# Changelog

All notable changes to **Madhumangal** are documented in this file.

## [0.2.0] - 2026-12-09

### Floating Pill & Assistant Overlay UX
- **48dp+ Minimized Floating Pill:** Replaced the compact floating orb with a `>= 48dp` floating pill featuring high-frequency **Mic** (Start/Stop Listening), **Interrupt**, **OCR**, and **Expand** buttons with `>= 44–48dp` touch targets.
- **Tap-to-Expand & Focus Safety:** Tap the pill body or Expand button to open the full unclipped action card; drag-to-move snaps cleanly to screen edges and enforces `FLAG_NOT_FOCUSABLE` when minimized so underlying app keyboards never lose focus.

### Voice Overlay, OCR, Interrupt & Greeting Fixes
- **Local Bitmap OCR & Overlay Fixes:** Wired the pure-Kotlin local glyph OCR engine into screen capture, fixed voice-launched session overlays, and improved QR + text overlay merging.
- **Interrupt & Barge-In:** Added live **Interrupt** controls across the assistant overlay and floating pill to cancel active AI thinking or TTS playback while keeping listening active.
- **Customisable Wake Greeting:** Added standard, Kahiye, and custom wake greeting modes in Assistant settings.

### Semantic Ask Cache & Embeddings Viewer
- **Injection-Proof Semantic Ask Cache:** Added local semantic caching for voice/text Q&A with a one-tap **Helpful** feedback control.
- **Embeddings Viewer Plugin:** Added an inspectable embeddings viewer plugin in the Plugins Manager.

### Waves 1–5 Platform & Companion Highlights
- **Wave 1–2 (Setup & Assistant Core):** Split 2-page onboarding with permission gate, real mic state + live waveform + per-session transcript, and Android 9933 pairing server/client fixes.
- **Wave 3 (Settings & Plugins):** Cleanly differentiated Smart, Advanced, and Developer tiers without duplicate controls, plus a swipe-up expandable Plugins Manager.
- **Wave 4 (Screen Scan & Capture):** Added live capture modes (Accessibility, MediaProjection, Auto), green overlay tuner, and default-off auto-speak toggle.
- **Wave 5 (Madhumangal Connect):** Added AnyDesk-style browser desktop companion UI and portable packaging workflow.

## [0.1.0-alpha.5] - 2026-12-07
- Previous alpha baseline (F-Droid reproducible 0.1.x series, upgradable beta channel, and voice-triggered screen scan).
