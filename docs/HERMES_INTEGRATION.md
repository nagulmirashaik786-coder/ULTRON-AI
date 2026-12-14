# Hermes Agent integration plan

Status: planning / compatibility gate. No Android runtime code has been changed.

## Goal

Keep ULTRON as the native Android owner-facing app and use NousResearch Hermes Agent as an optional delegated agent runtime. Existing ULTRON local commands, Groq/OpenAI-compatible chat, encrypted provider credentials, voice and memory must continue to work if Hermes is absent or stopped.

## Repository baseline inspected

- Native Kotlin + Jetpack Compose Android app.
- Existing `HybridBrain` makes direct OpenAI-compatible HTTPS chat requests and has local command/memory fallback.
- Existing `UltronVoice` handles optional ElevenLabs TTS.
- Current app does not contain a Hermes client, agent runtime, 12-agent implementation, creator-platform OAuth integration, or a tested task orchestration backend.

## Android compatibility findings (14 Dec 2026)

The upstream Hermes documentation describes a dedicated Android/Termux AArch64 package and the commands `hermes setup`, `hermes --tui`, and `hermes-acp`. However, the current upstream Termux page (checked 14 Dec 2026) says the package is currently broken, no stable Termux release is published, and only a canary APT channel is available. Treat installation as blocked until upstream removes that warning and a real OnePlus 9 install passes `hermes --version` and `hermes doctor`. Do not use canary for the production integration.

Upstream Termux guide:
https://hermes-agent.nousresearch.com/docs/getting-started/termux

The guide currently documents only the canary channel and explicitly warns that the package is unreliable. Its signing-key fingerprint must be verified exactly before any future install.

Upstream installation guide:
https://hermes-agent.nousresearch.com/docs/getting-started/installation

## Safe integration design

1. **Do not embed Hermes Python packages into the Android APK.** Keep the Kotlin app independent.
2. **Runtime adapter:** evaluate the supported Hermes ACP command/interface as the first candidate for a local Termux process bridge. Do not invent an HTTP endpoint or depend on an undocumented private API.
3. **Transport boundary:** define a narrow adapter interface in ULTRON (request, response, status, cancel) only after the ACP process lifecycle and Android-to-Termux invocation have been proven on-device.
4. **Fallback:** if Termux/Hermes is missing, killed by Android, offline, or errors, route back to the existing HybridBrain provider and local commands.
5. **Security:** never pass provider keys as command-line arguments; never log secrets; bind any local socket to loopback only; require an unpredictable per-install token if a local bridge is introduced.
6. **Approvals:** any external write, publish, account action, file deletion, or paid generation remains approval-gated in ULTRON.
7. **Memory:** do not silently merge Hermes memory with ULTRON notes. Define explicit import/export and deletion semantics first.
8. **Agents:** do not claim there are 12 agents until named roles, bounded concurrency, cancellation, tool permissions, and tests exist.

## Compatibility gate before Kotlin integration

- Install the official standard Termux app on an ARM64 Android device.
- Verify the upstream APT signing-key fingerprint exactly as documented; never disable signature checks or install unsigned packages.
- Wait until upstream no longer labels its Termux package broken.
- Install the stable Hermes APT package using the official guide.
- Capture and review `hermes --version`, `hermes doctor`, and `hermes-acp --help` output.
- Confirm an ordinary Hermes conversation with a deliberately selected provider.
- Confirm ACP request/response, cancellation, process restart, and memory continuity.
- Confirm Android battery/background behavior on the target OnePlus 9.
- Only then implement and test the Kotlin adapter.

## Acceptance criteria

- Existing ULTRON local commands and current AI provider continue to work with Hermes disabled.
- Hermes connection state is visible and never falsely reported as online.
- Request timeout, cancellation, process death, and malformed responses recover safely.
- No API keys appear in source, logs, intents, or process arguments.
- Approval is required for consequential actions.
- `./gradlew assembleDebug` and `./gradlew test` pass before any integration is called complete.
- Clearly report what was tested on CI versus the physical OnePlus 9.

## Current decision

Do not add a speculative network client or modify the current chat path yet. The upstream Termux package warning makes a code-level integration premature. The next implementation step is the on-device Hermes compatibility test; the adapter should be built against the verified ACP contract, not guessed.
