# Hermes Agent integration plan

Status: **blocked at the Android compatibility gate; no Hermes runtime is connected to IGRIS.**

## Goal
Keep IGRIS as the native Android owner-facing app and use NousResearch Hermes Agent as an optional delegated runtime only if it can be installed and operated reliably on the target OnePlus 9. Existing local commands, HybridBrain, encrypted provider credentials, voice and memory must continue to work when Hermes is absent or stopped.

## Repository baseline
- Native Kotlin + Jetpack Compose Android app.
- Existing HybridBrain supports OpenAI-compatible HTTPS chat and local command/memory fallback.
- Existing UltronVoice provides optional ElevenLabs TTS with Android TTS fallback.
- No Hermes client/runtime, tested ACP bridge, 12-agent execution system, creator-platform OAuth integration or tested task orchestration backend exists.

## Android compatibility findings (checked 16 Dec 2026)
The upstream Hermes Termux guide currently labels the Termux package broken, says no stable Termux release is published and describes only a canary APT channel. The canary channel is not suitable as a production dependency. Android may suspend or terminate background Termux processes. Treat installation and persistent execution as blocked until upstream provides a stable supported package and the target device passes the compatibility checklist.

Official guide:
https://hermesagent.com/docs/getting-started/termux

The upstream guide documents a signing-key fingerprint. Verify the fingerprint directly against the current official guide before installation; do not rely on a copied or stale fingerprint, disable signature checks or install unsigned packages.

## Safe integration design
1. Do not embed the Hermes Python runtime or package tree inside the Android APK.
2. Evaluate the documented Hermes ACP command/interface first; do not invent an HTTP endpoint or rely on undocumented private APIs.
3. Define a narrow Android adapter (request, response, status, cancel) only after ACP process lifecycle and Android-to-Termux invocation are proven on-device.
4. If Termux/Hermes is missing, killed, offline, timed out or returns malformed data, fall back to HybridBrain and local commands.
5. Never pass API keys as CLI arguments; never log secrets. If a local bridge is introduced, bind to loopback and require an unpredictable per-install token.
6. Keep external writes, publishing, account actions, file deletion and paid generation approval-gated.
7. Do not silently merge Hermes memory with IGRIS memory; define explicit import/export and deletion semantics.
8. Do not claim 12 agents until named roles, bounded concurrency, cancellation, tool permissions and tests exist.

## OnePlus 9 compatibility checklist
- Install the official standard Termux app on the ARM64 device.
- Confirm the upstream package is no longer marked broken.
- Verify the current official APT signing-key fingerprint exactly.
- Install only the official stable Hermes package when available.
- Capture and review `hermes --version`, `hermes doctor` and `hermes-acp --help`.
- Confirm a normal conversation using an intentionally selected provider.
- Verify ACP request/response, cancellation, process restart and memory continuity.
- Verify Android battery/background behavior on the OnePlus 9, including screen-off and app-switch conditions.
- Only after all checks pass, implement and test the Kotlin adapter.

## Acceptance criteria
- Existing IGRIS local commands and AI provider work with Hermes disabled.
- Hermes connection state is visible and never falsely reported as online.
- Timeout, cancellation, process death and malformed responses recover safely.
- No secrets appear in source, logs, intents or process arguments.
- Consequential external actions require owner approval.
- Unit tests and `assembleDebug` pass.
- CI verification and physical-device verification are reported separately.

## Current decision
Do not add a speculative network client or modify the current chat path yet. The current upstream Termux warning makes code-level Hermes integration premature. The next implementation step is the OnePlus 9 compatibility test; build the adapter against a verified ACP contract, not assumptions.
