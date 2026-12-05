# Phase 4 Design — Offline Speaker Diarization & Voice ID Clustering

**Branch:** `feature/phase-4-diarization`

## 1. Module & Dependency Layout
- Add `:plugins:diarization-sherpa` (`com.android.library`, `compileSdk = 36`, `minSdk = 26`, JDK 17) in `settings.gradle.kts` and `app/build.gradle.kts`.
- Dependencies: `:core:plugin-api`, `:core:database`, `:core:audio`, `kotlinx-coroutines-android`, Hilt (`@IntoSet` registration).
- Add `SpeakerIdentityOperations` contract in `:core:plugin-api` (`SttContracts.kt`) so `:plugins:voice-interrupter` stays decoupled from `:plugins:diarization-sherpa`.
- Room v6 -> v7 (`Migration6To7`): add nullable `displayName` and `mergedIntoId` columns to `SpeakerProfile`, plus retroactive update queries on `TranscriptUtteranceDao`.

## 2. Cosine Clustering Math (`SpeakerEmbeddingClusteringEngine`)
- L2-normalize each embedding `v` (`v_hat = v / ||v||_2`; guard zero-norm vectors safely).
- Cosine similarity against active (`mergedIntoId == null`) `SpeakerProfile.embeddingBlob` centroids (`float32` little-endian): `sim(a, b) = dot(a_hat, b_hat)`.
- Threshold `0.72f`:
  - `sim >= 0.72f`: reuse best matching profile, update centroid via running mean `c' = normalize((c * n + v_hat) / (n + 1))`, increment `sampleCount`.
  - `sim < 0.72f` (or no active centroids): mint sequential `SPEAKER_001`, `SPEAKER_002`, ... (`max(maxExistingIndex, totalCount) + 1`) and persist new `SpeakerProfile`.

## 3. Retroactive Rename & Merge Flow (`SpeakerIdentityManager`)
- `renameSpeaker(speakerId, displayName)`: updates `SpeakerProfile.displayName` & `label`, and updates all historical `TranscriptUtterance` rows matching `speakerId`.
- `mergeSpeakers(sourceId, targetId)`: combines centroids via sample-count weighted mean, marks `source.mergedIntoId = targetId`, updates transitive children, and retroactively reassigns all `TranscriptUtterance.speakerId` rows from `sourceId` to `targetId` with target's effective label.
- `findLastUnknownSpeakerId()`: locates most recent active unnamed `SPEAKER_%` utterance/profile for voice naming.

## 4. Honest Runtime Health & Pipeline Wiring
- `SherpaDiarizationPlugin` checks `<modelsDir>/diarization/` for a non-empty `*.onnx` file and injectable `SpeakerEmbeddingExtractor.isRuntimeAvailable`. Zero fake embeddings; reports `Unavailable/Degraded` when absent.
- `:plugins:voice-interrupter` parses dynamic `[customBotName], that voice was <Name>` / `वह आवाज़ <Name> की थी` -> `SpeakerIdentityOperations.renameSpeaker(...)`.
- `TranscriptionManager` / `AudioLivePipelineHelper` invokes healthy `DiarizationPlugin` via `PluginRegistry` and persists `TranscriptUtterance` with resolved `speakerId`.
