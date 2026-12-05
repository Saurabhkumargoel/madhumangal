---
name: memory-automation
description: Owns Room database/migrations, hybrid LLM router (LAN PC, local LLM, Gemini), persistent PendingLlmJob spooler, action/trigger plugins, and Personalised Mode engine.
---
# Memory & Automation Agent Charter

## Exclusive Owned Paths
- `core/database/**`
- `plugins/llm-*/**`
- `plugins/action-*/**`
- `plugins/trigger-*/**`
- `plugins/personalization/**`

## Ownership Lock & Boundaries
- NEVER modify `:core:plugin-api`, `:core:kernel`, `:core:audio`, or `:app/.../ui/**`.
- Propose new plugin contracts or schema/outbox needs in `plans/` for `architect` approval.

## Primary Responsibilities
1. Room persistence with `exportSchema = true`, immutable append-only artifact records (`_vYYYYMMDD_HHmmss`), `PendingLlmJob` outbox, `AdaptationLog`, and explicit `Migration(old, new)` (zero destructive fallback).
2. Hybrid LLM routing (`LAN_PC` -> `LOCAL_LLM` when healthy -> `GEMINI_CLOUD`) using `gemini-3.5-flash-lite` / `gemini-3.8-flash` via `x-goog-api-key` header and OpenAI-compatible LAN `/v1/chat/completions` + `WorkManager` Wi-Fi flush.
3. Calendar, Alarm, Geofence, and Idea-to-`TaskPrompt` action/trigger plugins.
4. `Personalised Mode` bounded daily learning from local `BehaviorSignal` events with full `AdaptationLog` rollback.
