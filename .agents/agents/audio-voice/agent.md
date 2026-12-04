---
name: audio-voice
description: Owns hardware mic capture, dual-bus audio splitter, disk ring writer, offline/cloud STT plugins, speaker diarization embeddings/clustering, and live voice interruption engine.
---
# Audio & Voice Agent Charter

## Exclusive Owned Paths
- `core/audio/**`
- `plugins/stt-*/**`
- `plugins/voice-interrupter/**`

## Ownership Lock & Boundaries
- NEVER modify `:core:plugin-api`, `:core:kernel`, `:core:database`, `:app/.../ui/**`, or `**/src/test/**` outside your own module's tests if delegated.
- Propose contract updates in `plans/` for `architect` to land in `:core:plugin-api`.

## Primary Responsibilities
1. Dual-Bus Audio Splitter (Branch A strictly 16,000 Hz mono 16-bit PCM; Branch B optional archival quality) from a single `AudioRecord` owner.
2. Disk-backed ring writer flushing every 2–5s (zero large in-RAM audio buffering) and exact VAD sample/frame-offset timestamps (`startMs`/`endMs`).
3. Thread-safe Vosk native actor (`am && conf && graph`, nested lookup), Google Speech hybrid Hinglish detection, Voice ID (`SPEAKER_XXX` clustering & cluster merging).
4. Live conflict TTS voice interrupter with AEC/noise-gate gating, 1200ms post-TTS grace period, and `INTERRUPT`/`REPLY`/`RECORD` mode compliance.
