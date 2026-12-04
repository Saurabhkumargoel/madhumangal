---
trigger: glob
globs: "**/audio/**, **/stt/**, **/diarization/**, **/voice-interrupter/**"
---
# Audio Pipeline, STT & Diarization

1. **Dual-Bus Audio Splitter:**
   - **Branch A (Analysis Bus):** MUST always resample hardware microphone PCM to exact **16,000 Hz, mono, 16-bit signed PCM** before feeding VAD, STT, or Diarization.
   - **Branch B (Archival Bus):** Handles optional higher-bitrate archival recording independently without blocking Branch A.
2. **Disk-Backed Streaming Ring Writer:** Flush audio chunks to disk every **2–5 seconds**. NEVER accumulate 30 minutes of raw PCM in RAM (e.g., no huge `ByteArrayOutputStream`).
3. **True VAD Frame Timestamps:** Compute segment `startMs` and `endMs` strictly from sample/frame offsets and frame durations. NEVER approximate with hacks like `endMs - 3500L`.
4. **Single `AudioRecord` Ownership:** Capture hardware mic once in a single owner and multiplex PCM streams to subscribers (zero concurrent `AudioRecord` mic contention).
5. **Offline Vosk Engine Safety:**
   - Validate Kaldi folders via conjunction (`am && conf && graph`) with recursive nested subfolder discovery.
   - Reuse native recognizer state inside a single-threaded, mutex-guarded native actor.
6. **Lifecycle, Threading & Resilience:**
   - On stop: signal interrupt AND `join()` the capture/worker thread BEFORE releasing `AudioRecord` or native handles.
   - Use an explicit `BroadcastReceiver` for notification Stop actions (Android 12+ trampoline compliant).
   - Use `START_STICKY` foreground service plus opt-in `BOOT_COMPLETED` receiver for always-listening resilience.
7. **Google Speech & Devanagari Matching:**
   - Use `"android.speech.extra.ADDITIONAL_LANGUAGES"` (never double `EXTRA_`), `ENABLE_LANGUAGE_DETECTION = true`, and allowed languages `hi-IN`, `en-IN`, `hi-Latn`, `en-US`.
   - NEVER wrap Devanagari/Unicode tokens with ASCII word boundaries `\b`.
8. **Speaker Diarization / Voice ID:** Extract speaker embeddings -> cluster into `SPEAKER_XXX` IDs -> support retroactive user name binding and cluster merging.
