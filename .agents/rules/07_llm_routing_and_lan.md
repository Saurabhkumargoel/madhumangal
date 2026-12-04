---
trigger: model_decision
description: "Rules for hybrid LLM routing, Gemini API calls, idea-to-prompt generation, and LAN PC spooling"
---
# Hybrid LLM Routing, Gemini Integration & LAN Spooling

1. **Configurable Routing Priority:**
   - Default resolution order: `LAN_PC` -> `LOCAL_LLM` -> `GEMINI_CLOUD`, configurable by the user.
   - Route to `LOCAL_LLM` ONLY when the on-device native runtime plugin passes `healthCheck()`; never fake local inference.
2. **Cloud Gemini Standards:**
   - Default background extraction / live conflict model: `gemini-3.5-flash-lite` (user-configurable).
   - Default deep synthesis / prompt-drafting model: `gemini-3.8-flash` (user-configurable).
   - Strictly FORBIDDEN: retired `gemini-1.5-flash` and `gemini-2.5-*` model identifiers.
   - Pass Gemini authentication keys strictly via the `x-goog-api-key` HTTP header. NEVER append `?key=` to URL query strings.
3. **Idea-to-Prompt Pipeline & Durable Outbox:**
   - Extracted ideas and actionable tasks synthesize into structured `TaskPrompt` payloads written to a persistent `PendingLlmJob` Room outbox.
4. **LAN PC Server & Offline Spooling:**
   - Target OpenAI-compatible LAN inference endpoints via `http://<ip>:<port>/v1/chat/completions` paired with lightweight `/health` probes and optional mDNS discovery.
   - If the LAN PC is unreachable or offline, retain jobs safely in `PendingLlmJob` and flush automatically via `WorkManager` upon Wi-Fi reconnection without dropping user memory.
5. **Cost & Network Transparency:** Expose active route telemetry and pending spool count cleanly so users know whether processing ran locally, over LAN, or via cloud.
