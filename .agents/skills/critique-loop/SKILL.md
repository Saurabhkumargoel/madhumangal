---
name: critique-loop
description: Multi-perspective critique rubric (Tech Lead, Product Manager, End User) and static quality gate verification checklist required before shipping any change.
---
# Multi-Perspective Critique & Static Gate Checklist

Before finalizing any phase, bug fix, or pull request, evaluate the implementation across three distinct lenses and verify every static gate.

## 1. Tech Lead Perspective
- **Architecture & Boundaries:** Does `:core:kernel` depend exclusively on `:core:plugin-api`? Are plugins isolated via Hilt multibindings?
- **Stability & Crash Safety:** Are null checks, exception boundaries, `AudioRecord` / socket shutdowns, and thread `join()` lifecycles exhaustive?
- **State & Storage Integrity:** Is state mutated via single sources of truth (`StateFlow`), Room schemas exported with migrations (zero `fallbackToDestructiveMigration`), and secrets encrypted?
- **File Discipline:** Are all Kotlin source files `<= 400 lines` with clean single-responsibility helpers?

## 2. Product Manager Perspective
- **Scope Completeness:** Were every user requirement, mode rule (`INTERRUPT`, `REPLY`, `RECORD`, `Personalised Mode`), and edge case implemented without shortcuts?
- **Feedback & Honesty:** Do missing weights, offline LAN PCs, or disabled permissions surface clear status (`healthCheck()`) and spool/recovery actions instead of fake UI or silent failures?
- **Safe Actions:** Are destructive runs guarded with confirmations and undo/reset paths (e.g., `AdaptationLog` 1-tap reset)?

## 3. End User Perspective
- **Visual Polish:** Does the UI adhere to curated dark OLED tones (`#0F141C` -> `#07090E`), calm slate borders (`#222F3E`), Material You / crisp Light theme, and zero neon clutter?
- **Ergonomics:** Are touch targets `>= 44.dp`, gestures isolated (checkbox vs. row tap), and priority back-navigation predictable?
- **Effortless Defaults:** Do smart defaults (16 kHz analysis bus, `Personalised Mode` master toggle, priority LLM routing) work immediately out of the box?

## 4. Mandatory Static Gate Checklist
Run `.agents/skills/android-verify/SKILL.md` and confirm ALL return zero violations:
- [ ] Max Kotlin file length `<= 400 lines`
- [ ] Zero `runBlocking` calls in `src/main`
- [ ] Zero `fallbackToDestructiveMigration` calls anywhere
- [ ] Zero retired `gemini-1.5-flash` or `gemini-2.5-*` strings
- [ ] Zero `?key=` Gemini query-string API key leaks
- [ ] Zero legacy `GoodEcho`, `com.echo`, `GoodBot`, or `Echo AI` references
- [ ] 100% green `./gradlew testDebugUnitTest` and verified `.shared/Madhumangal_v*.apk` on disk
