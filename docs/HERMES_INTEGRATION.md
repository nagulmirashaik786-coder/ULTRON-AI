# Hermes Agent integration plan

Status: **Android adapter and 12-profile setup script are source-implemented; live Hermes runtime remains blocked at the Android compatibility gate.**

## Goal
Keep IGRIS as the native Android owner-facing app and use NousResearch Hermes Agent as an optional delegated runtime only if it can be installed and operated reliably on the target OnePlus 9. Existing local commands, HybridBrain, encrypted provider credentials, voice and memory must continue to work when Hermes is absent or stopped.

## Repository baseline
- Native Kotlin + Jetpack Compose Android app.
- Existing HybridBrain supports OpenAI-compatible HTTPS chat and local command/memory fallback.
- Existing voice module provides optional ElevenLabs TTS with Android TTS fallback.
- A dedicated Hermes HTTP API client is implemented in source; it is not yet connected to a live Hermes runtime.
- A Termux provisioning script defines 12 specialist profiles and configures profile-based delegation; it has not been run on the owner's phone.
- No tested Android-to-Termux process bridge or physical-device runtime integration exists.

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
- https://hermesagent.com/docs/user-guide/features/api-server

## Implemented IGRIS API adapter

The Android client uses the documented Hermes API server rather than attempting to spawn a Termux process from the Android app:

- `GET /health` and authenticated `GET /v1/capabilities` verify the live server and confirm run submission/status/cancellation/approval support.
- `POST /v1/runs` submits a mission with an idempotency key and stable IGRIS session ID.
- `GET /v1/runs/{id}` polls the real run state and captures output/errors.
- `POST /v1/runs/{id}/stop` requests cancellation.
- Pending `pending_controls` are surfaced in IGRIS with explicit **Approve once** and **Deny** actions. IGRIS never auto-approves a gated tool action.
- The API key is encrypted using Android Keystore AES-GCM. Remote servers must use HTTPS; cleartext is permitted only for localhost.
- The app reports disconnected/failed states instead of showing a false online badge.

The adapter is source-implemented. It cannot connect until the Hermes API server is installed, configured and running in Termux. Default URL: `http://localhost:8642`. The user enters the API key printed by the setup script in the IGRIS Agents panel.

## 12-profile provisioning

The script `scripts/setup_igris_hermes_agents.sh`:

1. Checks Hermes version (0.22.5+) and requires `hermes doctor` to pass.
2. Creates or updates 12 named specialist profiles: mission lead, researcher, Android engineer, backend engineer, UI designer, creator editor, audio/voice, security auditor, automation, quality tester, documentation and growth analyst.
3. Installs/enables the official `advanced-delegation` plugin.
4. Configures profile-route delegation with up to 12 concurrent child agents and a maximum delegation depth of one.
5. Enables the Hermes API server, creates/preserves a random API key in Termux `.env` with owner-only permissions, and starts the gateway.
6. Prints the key once so the owner can enter it into IGRIS; it is not committed to GitHub or passed as a CLI argument.

CI runs `bash -n scripts/setup_igris_hermes_agents.sh`. This proves shell syntax only; it does not validate Hermes CLI command compatibility or provision agents. The script has not been executed on the phone, so no live profiles or runtime are claimed as complete.

The profile-routing plugin allowlists profiles for delegation. Cloned profiles can share provider credentials and terminal/tool permissions from the source profile. Review the tool and terminal access of the source profile before running the script; an agent profile is not a security sandbox.

## Safe integration design
1. Do not embed the Hermes Python runtime or package tree inside the Android APK.
2. Keep the Android adapter on the documented HTTP API server contract; do not invent endpoints.
3. If a direct Android-to-Termux process bridge is considered later, prove its lifecycle, process ownership and permissions on-device before implementing it.
4. If Termux/Hermes is missing, killed, offline, timed out or returns malformed data, fall back to HybridBrain and local commands.
5. Never pass API keys as CLI arguments; never log secrets. Remote API servers must use HTTPS; keep local API access bound to loopback.
6. Keep external writes, publishing, account actions, file deletion and paid generation approval-gated.
7. Do not silently merge Hermes memory with IGRIS memory; define explicit import/export and deletion semantics.
8. Report actual named-agent execution, bounded concurrency, cancellation and approval evidence; never infer agent execution from profile creation.

## OnePlus 9 compatibility checklist
- Confirm the upstream Termux Android package is supported before installation.
- Verify the current official APT signing-key fingerprint exactly.
- Install only the official package; never disable package signature verification.
- Install Hermes using the current official instructions.
- Capture and review `hermes --version`, `hermes doctor` and the current API-server help/config.
- Run the provisioning script and verify all 12 profiles and the delegation allowlist.
- Start the API server and verify health/capabilities from the OnePlus 9.
- Save the API key in IGRIS and verify connected/disconnected states.
- Exercise run submission, real specialist delegation, status, approval, cancellation and restart.
- Verify Android battery/background behavior, including screen-off and app-switch conditions.

## Acceptance criteria
- Existing IGRIS local commands and AI provider work with Hermes disabled.
- Hermes connection state is visible and never falsely reported as online.
- Timeout, cancellation, process death and malformed responses recover safely.
- No secrets appear in source, logs, intents or process arguments.
- Consequential external actions require owner approval.
- Unit tests and `assembleDebug` pass.
- Live runtime and physical-device verification are reported separately from CI.

## Current decision
The IGRIS identity, Android API adapter and 12-profile provisioning script are present on `feature/hermes-integration-plan`. Latest CI passed, including unit tests, APK build and setup-script syntax validation. The remaining blocker is the supported Termux/Hermes install and real-device runtime verification. Do not bypass upstream compatibility warnings or disable package signature checks.
