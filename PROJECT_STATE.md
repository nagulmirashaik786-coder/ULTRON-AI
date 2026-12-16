# IGRIS — Persistent Project State

This file records verified implementation state and separates source presence, cloud CI and physical-device verification.

## Product requirements
- Native Android app for OnePlus 9 / Android 14; no website/PWA replacement.
- Electric-blue and midnight-navy interface; English, Telugu and Hindi interaction.
- Creator workflows for Shorts/Reels and long-form drafts, local media editing, captions, music and voice-over.
- Multiple channels only after owner-authorized account connection.
- Explicit owner approval before publishing, uploading, paid generation, destructive changes, account linking or sensitive permissions.
- Free-first architecture; disclose unavoidable paid services.

## Repository and build
- Repository: https://github.com/nagulmirashaik786-coder/ULTRON-AI
- Active branch: `feature/hermes-integration-plan`; do not merge or push to `main` without owner approval.
- Application ID: `com.ultron.ai` (legacy package identifier; do not rename paths casually).
- Kotlin + Jetpack Compose; compile/target SDK 35; min SDK 26; Java 17.
- Android beta version 1.1 (versionCode 2).
- GitHub Actions runs unit tests and `assembleDebug`, uploads test reports and APK. This is cloud CI, not device testing.

## Implemented source features
- IGRIS cool-blue/midnight-navy dashboard; CORE, AI, TASKS, MEMORY, STUDIO and DOWNLOADS navigation; AGENTS and SECURITY panels reachable from dashboard modules.
- Android speech-recognition hand-off and Text-to-Speech foundation.
- A user-controlled “Hey IGRIS” foreground wake-word listener has been added; CI passed on commit `e947c21`, but wake-word reliability/background/battery behavior is not yet tested on the physical OnePlus 9.
- Optional ElevenLabs TTS with encrypted API-key storage, configured voice-ID validation, STOP cancellation and Android TTS fallback. ElevenLabs requires the owner's key and may incur usage charges.
- English, Telugu-transliterated and Hindi-transliterated local task commands: add, complete, delete, list and clear completed.
- Hybrid AI/provider configuration foundation; no provider credentials committed.
- User-initiated direct HTTP/HTTPS media downloads through Android DownloadManager. Protected social-media streams, DRM, paywalls and platform restrictions are not bypassed.
- Creator Studio: local video import/preview, seek, single-clip trim/export, multi-clip queue/reordering, per-clip trim, combined MP4 export through Media3, trimmed timeline/duration calculations, captions, SRT export, timed-caption burn-in, background music mix, independent source/music volume, AAC voice-over recording/preview/delete, voice-over volume and configurable narration offset.
- Export hardening: validate non-empty MP4 output, read back MediaStore bytes before publication, delete incomplete MediaStore rows/files, and release MediaMuxer after successful trim.
- Creator Studio preview and voice recorder resources are now explicitly released when the panel is disposed; CI for this latest source change is pending until its Actions run completes.
- Local specialist mission planner produces a proposed work plan; it is not a set of independently executing cloud agents.
- Security-lab screen validates one hostname/IP and written authorization scope; it does not currently run scans or exploits.

## Latest completed CI before the newest source change
- Branch: `feature/hermes-integration-plan`
- Commit: `6ba0b576bc5b48a910a3b5dab967a6fd2ddf9898`
- Workflow run: https://github.com/nagulmirashaik786-coder/ULTRON-AI/actions/runs/49756338897
- Unit tests: passed; Android debug APK: built successfully.
- Artifact: `IGRIS-debug-apk`, artifact ID `16980035372`.
- Newer commit `b13e70898c42c43bd65489827d44a614daffe087` adds Creator Studio preview cleanup; its CI must pass before it is considered verified.

## Not implemented or not yet verified
- Wake-word service source and cloud build are present; physical-device validation is still pending.
- No genuine crossfade transitions in current Media3 Composition sequence export.
- Advanced multi-track editing and track compositing are incomplete.
- YouTube/Instagram OAuth, channel management, analytics integration and publishing are incomplete.
- No autonomous cloud multi-agent execution; current agent feature is a local planner.
- Security module is not a professional penetration-testing suite.
- No iOS build exists.
- Hermes is not embedded. A dedicated Android Hermes Gateway API client now supports live health/capability checks, idempotent run submission, run-status polling, cancellation, explicit approve-once/deny controls for pending tool approvals, and Android Keystore-encrypted API-key storage. It defaults to localhost:8642; remote servers require HTTPS. This source change still needs final CI and physical-device validation.
- `scripts/setup_igris_hermes_agents.sh` checks Hermes 0.22.5+, runs diagnostics, provisions 12 Hermes specialist profiles, enables the official advanced-delegation plugin, configures profile-based routing (up to 12 concurrent children), enables the API server and starts the gateway. It preserves the API key in Termux `.env` and prints it for entry into IGRIS. The script has not been run on the user's phone. The current official Termux guide still marks the Android package unreliable, so actual runtime connection remains blocked until a supported package works on-device.
- No physical OnePlus 9 tests yet: Media3 rendering, audio synchronization, microphone permission flow and lifecycle behavior remain unverified.

## Next engineering priorities
1. Verify the newest Creator Studio lifecycle change in CI.
2. Continue Creator Studio reliability, cancellation and supported editing improvements.
3. Expand automated coverage for media helpers and voice-command behavior.
4. Prepare an on-device acceptance checklist; owner installs the verified APK on OnePlus 9.
5. Implement official YouTube APIs only after owner approval and supported OAuth/account setup.
6. Advance agent execution only with bounded concurrency, cancellation, tool permissions, audit history and truthful runtime status.
7. Expand safe security-learning labs with explicit scope, allowlists, rate limits, cancellation and audit history.
8. Pass CI for the Hermes API client; install a supported official Hermes Termux package, run the 12-profile setup script, and verify gateway health, delegated runs, status and cancellation on the OnePlus 9.

## Engineering and safety principles
- Never claim a feature works until built and tested; label CI-only vs device-tested.
- Never commit API keys, passwords, OAuth tokens or private credentials.
- Use official APIs and user-authorized access; do not bypass Android permissions, account security, platform protections, DRM or another person's privacy.
- Never pass secrets as CLI arguments or log them.
- Preserve fallback if optional services are missing, offline, timed out or killed.
- Publishing, account linking, paid services, destructive changes and sensitive actions require owner approval.
