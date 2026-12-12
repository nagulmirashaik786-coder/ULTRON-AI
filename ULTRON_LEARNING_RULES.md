# ULTRON Learning & Continuous Improvement

## Core loop
Every failure or unexpected result must follow this loop:

1. **Detect** — capture the exact error, failing step, timestamp, app version, and relevant environment details.
2. **Diagnose** — identify the root cause from logs or a reproducible test. Do not guess.
3. **Record** — add a short entry to the project failure log: symptom, root cause, fix, verification, and prevention rule.
4. **Fix** — make the smallest reliable change that addresses the root cause.
5. **Test** — rerun the failed test/build and run related regression checks.
6. **Prevent recurrence** — add a guard, automated test, configuration check, or documentation note.
7. **Review** — periodically inspect repeated failures and improve the architecture, not just the immediate symptom.

## Rules
- Never mark a failure as fixed until a fresh test passes.
- Never hide, silence, or skip a failing test just to get a green build.
- Do not repeat a previously recorded failed approach without new evidence or a clear reason.
- Prefer root-cause fixes over temporary workarounds.
- Keep changes small enough to review and revert.
- Keep a record of successful fixes so future sessions can reuse them.
- When context is refreshed, read this file, PROJECT_STATE.md, and the latest CI results before changing code.
- ULTRON may improve its own code only through reviewable changes and tests; it must not silently change permissions, publish content, expose credentials, or weaken security.

## Failure log

### 2026-12-12 — Android CI build failed: AndroidX property missing
- **Symptom:** GitHub Actions failed at `:app:checkDebugAarMetadata`.
- **Root cause:** AndroidX dependencies were used, but `android.useAndroidX` was not enabled.
- **Fix:** Add `android.useAndroidX=true` in the root `gradle.properties`.
- **Verification:** A new GitHub Actions build must pass before considering this resolved.
- **Prevention:** Keep AndroidX enabled in all Android builds and inspect the earliest failing Gradle task before changing dependencies.

## Improvement backlog
- Add automated unit tests for core assistant logic.
- Add build and static-analysis checks to pull requests.
- Add crash reporting that respects user privacy and consent.
- Add multilingual voice tests for English, Telugu, and Hindi.
- Add secure, owner-authorized account connection tests.
- Track feature completion and known limitations in PROJECT_STATE.md.
