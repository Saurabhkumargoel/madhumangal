---
name: dev-loop
description: End-to-end 8-step autonomous development workflow for Madhumangal v2.0 (plan, code, test, self-correct, build & verify, compact post-mortem, critique, and branch commit).
---
# Autonomous Development Loop (`dev-loop`)

Execute all 8 steps sequentially without premature pauses whenever implementing a phase, feature, or bug fix.

## Step 1: Plan & Design (`plans/phase-<N>-design.md`)
- Decompose every user requirement, edge case, module contract, and state transition into an atomic checklist inside `plans/phase-<N>-design.md` before modifying Kotlin code.
- Identify owning subagents per `AGENTS.md` (max 3 concurrent coding agents) and verify cross-module contracts in `:core:plugin-api`.
- Map Binder/IPC limits, Room migrations, threading lifecycles, and error recovery paths up front.

## Step 2: Code Within Ownership Boundaries
- Implement complete, production-ready Kotlin code respecting `.agents/rules/01_safeguards_and_limits.md` (`<= 400 lines/file`, zero stubs, zero fake data).
- Never mutate files outside your assigned module lock.

## Step 3: Mandatory Automated Unit Tests
- Add dedicated `*Test.kt` unit tests covering every requirement, edge case, state transition, VAD/ring-writer synthetic waveform behavior, and Room migration.

## Step 4: Self-Correct & Assert 100% Green
- Run `./gradlew testDebugUnitTest`.
- Inspect failures independently, fix root causes, and re-run until 100% passing.

## Step 5: Build & Cross-Platform Artifact Verification
- Execute `./gradlew assembleDebug` and run `.agents/skills/android-verify/SKILL.md`.
- Confirm newest `.shared/Madhumangal_v*.apk` exists on disk, is non-zero in size, has the current build timestamp, and passes all static gates.

## Step 6: Compact Post-Mortem (`docs/postmortems/YYYY-MM.md`)
- Append a concise incident/phase entry capped at **<= 25 lines**:
  - **Root Cause** (or Design Problem)
  - **Fix / Implementation**
  - **Regression Test**

## Step 7: Multi-Perspective Critique
- Execute `.agents/skills/critique-loop/SKILL.md` across **Tech Lead**, **Product Manager**, and **End User** perspectives plus the static gate checklist.

## Step 8: Branch Commit & Gated Push
- Work strictly on `feature/<short-desc>`, `bug/<short-desc>`, `hotfix/<short-desc>`, or `chore/<short-desc>`.
- Commit clean changes after all gates pass; push to `origin` only once `qa-verifier` signs off green.
