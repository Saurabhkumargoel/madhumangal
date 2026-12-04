---
trigger: always_on
---
# Safeguards, Code Limits & Purity Invariants

1. **File Size Hard Ceiling:** Keep every `.kt` file `<= 400 lines`. Refactor large screens, coordinators, or repositories into cohesive collaborators before committing. Zero business logic inside Composables.
2. **Zero Fake Data / No Mocking in Production:** Never simulate STT, LLMs, diarization, or network results using hardcoded phrase dictionaries or fake outputs in `src/main`. Return structured failure/unavailable states when a runtime or weight is absent.
3. **Zero Placeholders:** `// TODO`, `/* To be completed */`, empty stubs, or `pass`-style dummy bodies are forbidden.
4. **Zero Phantom UI:** Render only models, plugins, or capabilities whose concrete plugin implementation returns `healthCheck() == Healthy`.
5. **Banned Blocking & Fragile Constructs:**
   - Zero `runBlocking` inside `src/main`.
   - Zero `System.gc()` calls.
   - Zero regex-based JSON parsing; use `JSONObject` or `kotlinx.serialization`.
6. **Dynamic Bot Identity:** Zero hardcoded `"Madhu"`, `"GoodBot"`, `"GoodEcho"`, `"Echo AI"`, or `"com.echo"` string literals in logic, logs, prompts, or manifests. Always resolve identity dynamically from user preferences/configuration.
7. **Execution Discipline:** Stay focused on the active engineering scope and planned milestones; never derail into unrelated IDE, browser, or side tasks.
8. **Synthetic Tests Only:** Unit-test audio decoders, ring writers, and VAD paths with deterministic synthetic PCM waveforms (silence, impulse, sine waves) without production mocks.
