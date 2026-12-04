---
trigger: always_on
---
# Modular Plugin Architecture

1. **Dependency Inversion:** `:core:kernel` MUST depend ONLY on pure Kotlin interfaces, value objects, and flow contracts declared in `:core:plugin-api`.
2. **Plugin Isolation:** Every domain capability lives in its own isolated `:plugins:*` Gradle module:
   - STT engines (`:plugins:stt-*`)
   - Speaker diarization / voice ID
   - LLM providers (`:plugins:llm-*`)
   - LAN spooler & sync
   - System actions (`:plugins:action-*` — calendar, alarm, reminders)
   - Contextual triggers (`:plugins:trigger-*` — geofence, schedule)
   - Operating mode policies (`ModePolicy`)
   - `Personalization` engine (`:plugins:personalization`)
   - Live voice interrupter (`:plugins:voice-interrupter`)
3. **DI Multibinding Registration:** Plugins self-register into the kernel via Hilt `@IntoSet` or `@IntoMap` bindings inside their own DI modules.
4. **Zero-Edit Core Swappability:** Enabling, disabling, swapping, or adding a plugin MUST NOT require any edit to `:core:kernel` or existing peer plugins.
5. **Runtime Health Contract:** Every plugin exposes `healthCheck()` reporting readiness (weights present, permissions granted, endpoint reachable, API key configured) before UI or schedulers invoke it.
6. **Module Boundary Enforcement:** Agents must respect ownership locks in `AGENTS.md`; shared contract changes land in `:core:plugin-api` via `architect` first.
