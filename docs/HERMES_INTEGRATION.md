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

IGRIS Android now has a dedicated Hermes Gateway API client. It uses the documented HTTP API rather than attempting to spawn a Termux process from the Android app:
- `GET /health` and authenticated `GET /v1/capabilities` verify the live server and confirm run submission/status/cancellation support.
- `POST /v1/runs` submits a mission with an idempotency key and stable IGRIS session ID.
- `GET /v1/runs/{id}` polls the real run state and captures output/errors.
- `POST /v1/runs/{id}/stop` requests cancellation.
- Pending `pending_controls` are surfaced in IGRIS with explicit **Approve once** and **Deny** actions using the documented run-approval endpoint. IGRIS never auto-approves a gated tool action.
- The API key is encrypted using Android Keystore AES-GCM. Remote servers must use HTTPS; cleartext is permitted only for the localhost hostname.
- The app reports disconnected/failed states instead of showing a false online badge.

The IGRIS Android adapter is source-implemented but has not yet passed cloud CI or a physical OnePlus 9 test. It cannot connect until the Hermes API server is installed, configured and running in Termux. The default server URL is `http://localhost:8642`; the official API server defaults to loopback port 8642. The user enters the API key printed by the setup script in the IGRIS Agents panel.

The setup script `scripts/setup_igris_hermes_agents.sh` checks Hermes version (0.22.5+), `hermes doctor` and ACP health; provisions 12 named specialist profiles, installs/enables the official `advanced-delegation` plugin, configures profile-based delegation with up to 12 concurrent child agents, enables the Hermes API server, and starts the gateway. The script keeps the API key in the Termux-only `.env` file with owner-only permissions and prints it for entry into IGRIS. The script has not been executed on the phone; its effects are not yet present on the user's device. The profile-routing plugin and cloned profiles share provider credentials and terminal permissions, so they must be reviewed before use.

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
Do not add a speculative network client or modify the current chat path yet. The Android API adapter and 12-profile provisioning script are now present in the IGRIS branch. The remaining runtime gate is to install a supported Hermes Termux package, run the setup script, verify gateway health and exercise real run/cancel flows on the OnePlus 9. The official guide still labels the current Termux package unreliable; do not bypass that warning or disable package signature checks.
