# Hermes Agent integration plan

Status: **blocked at the Android compatibility gate; no Hermes runtime is connected to IGRIS.**

## Goal
Keep IGRIS as the native Android owner-facing app and use NousResearch Hermes Agent as an optional delegated runtime only if it can be installed and operated reliably on the target OnePlus 9. Existing local commands, HybridBrain, encrypted provider credentials, voice and memory must continue to work when Hermes is absent or stopped.

## Repository baseline
- Native Kotlin + Jetpack Compose Android app.
- Existing HybridBrain supports OpenAI-compatible HTTPS chat and local command/memory fallback.
- Existing UltronVoice provides optional ElevenLabs TTS with Android TTS fallback.
- No Hermes client/runtime, tested ACP bridge, 12-agent execution system, creator-platform OAuth integration or tested task orchestration backend exists.

## Android compatibility findings (rechecked 16 Dec 2026)

The current official NousResearch Termux guide still explicitly warns that the Android package is broken/unreliable, no stable Termux release is published, and only the canary APT channel is documented. Android may suspend or terminate background Termux processes. Do not treat a canary install as a production-ready runtime.

Official guide:
https://hermesagent.com/docs/getting-started/termux

The guide publishes a signing-key fingerprint, but it must be verified against the live official guide at installation time. Stop on any mismatch. Never disable APT signature verification or install unsigned packages.

The official guide also confirms Android-specific limits: no bundled Chromium or Docker, no Termux:API microphone/clipboard adapters, and optional integrations may lack Android support. A Termux CLI existing on the phone does not establish reliable background execution or local voice support.

## Verified upstream integration contract

The current official Hermes documentation describes these programmatic interfaces:

- **ACP:** JSON-RPC over stdio, launched with `hermes acp` (or `hermes-acp`). This is the documented agent-client interface and supports sessions, prompt submission, streamed message/tool events, permission requests and cancellation.
- **ACP health checks:** `hermes acp --version` and `hermes acp --check`.
- **TUI gateway:** JSON-RPC over stdio or WebSocket for richer host control; its WebSocket protocol is gateway-specific and must not be guessed or recreated from an assumed endpoint.
- **API server:** HTTP + Server-Sent Events for OpenAI-compatible frontends; this is a separate documented interface, not an ACP transport.

Official references:
- https://hermesagent.com/docs/user-guide/features/acp
- https://hermesagent.com/docs/developer-guide/programmatic-integration
- https://hermesagent.com/docs/developer-guide/acp-internals

IGRIS has not yet launched any of these interfaces on-device. The documented ACP protocol is now the preferred candidate for a future narrow adapter, but implementation must wait until the Hermes process can be installed, launched, kept alive and cancelled reliably on the OnePlus 9.

## Safe integration design
1. Do not embed the Hermes Python runtime or package tree inside the Android APK.
2. Use the documented ACP stdio JSON-RPC interface as the preferred integration candidate; do not invent an HTTP endpoint or rely on undocumented private APIs.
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
Do not add a speculative network client or modify the current chat path yet. The current upstream Termux warning makes a live Hermes runtime premature. The official ACP contract is documented above; the next implementation step is still the OnePlus 9 runtime compatibility test. Build the adapter only after process launch, ACP request/response, cancellation and restart are proven on-device.
