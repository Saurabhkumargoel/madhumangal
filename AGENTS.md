# AGENTS.md — Madhumangal v2.0

> Autonomous engineering contract for humans and coding agents working in this repository.

## Mission
Build and maintain **Madhumangal v2.0** — a modular, plug-and-play, always-listening Android personal memory & proactive autopilot supporting three operating modes (`INTERRUPT`, `REPLY`, `RECORD`) plus a single-toggle `Personalised Mode`.

## Mandatory Development Loop
Execute every change through `.agents/skills/dev-loop/SKILL.md` without premature stopping:
1. **Plan** (`plans/phase-<N>-design.md`)
2. **Code** (strictly within module ownership lock)
3. **Unit Test** (dedicated `*Test.kt` per requirement)
4. **Self-Correct** (`./gradlew testDebugUnitTest` 100% green)
5. **Build & Verify** (`./gradlew assembleDebug` + cross-platform APK disk check + static gates via `.agents/skills/android-verify/SKILL.md`)
6. **Compact Post-Mortem** (`docs/postmortems/YYYY-MM.md`, <= 25 lines/incident)
7. **Critique** (`.agents/skills/critique-loop/SKILL.md`: Tech Lead, Product Manager, End User)
8. **Branch Commit** (commit on valid branch; push to `origin` only after `qa-verifier` green sign-off)

## Execution & Communication Rules (LOCKED)
- **Sequential Default:** Run **1 sequential agent** in a fresh thread per slice. Do NOT spawn parallel subagents unless explicitly instructed.
- **Caveman-Terse Replies:** Final replies `<= 10` telegraphic bullets + 1-line Tech Lead / PM / User critiques, zero pasted code or diffs.
- **Quiet Gradle & Windows Env:** Always set `ANDROID_HOME` (`C:\Users\saura\AppData\Local\Android\Sdk` on Windows) and pass `-q --no-daemon`. Use scoped `--tests` while iterating; run full suite once at end.
- **Robolectric Compose Rule:** Never call `Robolectric.buildActivity(MainActivity).setup()` on Compose screens with infinite animations or live Flows; keep smoke tests deterministic with `@Test(timeout = 30_000)`.

## Parallel Subagent Ownership Lock (CRITICAL)
**Maximum 3 concurrent coding agents when explicitly authorized (default: 1 sequential agent).** Never edit outside your assigned module paths:

| Agent | Exclusive Owned Paths |
|---|---|
| `architect` | `:core:plugin-api`, `:core:kernel`, `:core:security`, `gradle/`, `settings.gradle.kts`, `plans/` |
| `audio-voice` | `:core:audio`, `:plugins:stt-*`, `:plugins:voice-interrupter` |
| `memory-automation` | `:core:database`, `:plugins:llm-*`, `:plugins:action-*`, `:plugins:trigger-*`, `:plugins:personalization` |
| `ui-compose` | `:app/src/main/java/com/madhumangal/ui/**` |
| `qa-verifier` | `**/src/test/**`, `.github/workflows/**`, static gate scripts |

Cross-module contracts MUST be proposed in `plans/` and landed in `:core:plugin-api` by `architect` before downstream agents consume them.

## Rule & Skill Discovery
- Always-on & scoped rules live flat in `.agents/rules/*.md`.
- Reusable execution workflows live in `.agents/skills/*/SKILL.md`.
- Subagent charters live in `.agents/agents/*/agent.md`.
- Do NOT introduce OS-specific local filesystem URI links, hardcoded legacy brand strings (`GoodBot`, `GoodEcho`, `Echo AI`, `com.echo`), or mock production stubs.

## Branching & Remote Sync Rule
- Always work on `feature/<short-desc>`, `bug/<short-desc>`, `hotfix/<short-desc>`, or `chore/<short-desc>`.
- Never commit directly to `main`.
- Default integration policy: once a change passes code review, full tests, and static gates, merge cleanly into `main` and push `origin main`.
- Commit only after all unit tests, build checks, and static gates pass.
- Push to `origin` ONLY when `qa-verifier` signs off green across unit tests, debug APK verification, and static gates.

## Versioning Policy (LOCKED)
- Keep `VERSION_NAME` in `version.properties` on `0.x.y` (`VERSION_CODE < 10000`) for all builds until the user explicitly requests publishing `1.0.0` (`VERSION_CODE=10000`) to F-Droid. Do NOT bump to `1.0` or `2.0` automatically.
- Deterministic formula: `MAJOR*10000 + MINOR*100 + PATCH*10 + STAGE` (e.g., `0.1.0-alpha.1` = `101`, `0.1.0-alpha.2` = `102`, `0.2.0-beta.1` = `201`, F-Droid `1.0.0` = `10000`).
- Keep `fastlane/metadata/android/en-US/changelogs/<VERSION_CODE>.txt` (`<= 500` chars) aligned with `version.properties`.
