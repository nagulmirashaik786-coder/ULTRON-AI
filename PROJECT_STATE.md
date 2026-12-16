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
- Android beta version 1.2 (versionCode 3).
- GitHub Actions runs setup-script shell syntax validation, unit tests and `assembleDebug`, then uploads test reports and APK. This is cloud CI, not device testing.

## Implemented source features
- IGRIS cool-blue/midnight-navy dashboard; CORE, AI, TASKS, MEMORY, STUDIO and DOWNLOADS navigation; AGENTS and SECURITY panels reachable from dashboard modules.
- Android speech-recognition hand-off and Text-to-Speech foundation.
- A user-controlled “Hey IGRIS” foreground wake-word listener is present in source; wake-word reliability/background/battery behavior is not yet tested on the physical OnePlus 9.
- Optional ElevenLabs TTS with encrypted API-key storage, configured voice-ID validation, STOP cancellation and Android TTS fallback. ElevenLabs requires the owner's key and may incur usage charges.
- English, Telugu-transliterated and Hindi-transliterated local task commands: add, complete, delete, list and clear completed.
- Hybrid AI/provider configuration foundation; no provider credentials committed.
- User-initiated direct HTTP/HTTPS media downloads through Android DownloadManager. Protected social-media streams, DRM, paywalls and platform restrictions are not bypassed.
- Creator Studio: local video import/preview, seek, single-clip trim/export, multi-clip queue/reordering, per-clip trim, combined MP4 export through Media3, trimmed timeline/duration calculations, captions, SRT export, timed-caption burn-in, background music mix, independent source/music volume, AAC voice-over recording/preview/delete, voice-over volume and configurable narration offset.
- Export hardening: validate non-empty MP4 output, read back MediaStore bytes before publication, delete incomplete MediaStore rows/files, and release MediaMuxer after successful trim.
- Creator Studio preview and voice recorder resources are explicitly released when the panel is disposed.
- Local specialist mission planner produces a proposed work plan; it is not a set of independently executing cloud agents.
- Security-lab screen validates one hostname/IP and written authorization scope; it does not currently run scans or exploits.

## Hermes integration and 12-agent preparation
- Hermes is not embedded in the Android APK. The dedicated Android Hermes Gateway API client supports health/capability checks, run submission with idempotency key, run-status polling, cancellation, explicit approve-once/deny controls for pending tool approvals, and Android Keystore AES-GCM API-key storage. Default URL is localhost:8642; remote servers require HTTPS.
- `scripts/setup_igris_hermes_agents.sh` checks Hermes version (0.22.5+) and `hermes doctor`; provisions 12 named specialist profiles, installs/enables the official `advanced-delegation` plugin, configures profile-based routing (up to 12 concurrent child agents), enables the API server and starts the gateway.
- The script preserves API_SERVER_KEY in Termux `.env` with owner-only permissions and prints it for entry into IGRIS. It has not been executed on the user's phone; no profiles or runtime have been verified on-device.
- CI validates script shell syntax with `bash -n`; this does not prove Hermes CLI commands or live provisioning work.
- Profile cloning shares provider credentials and terminal/tool access; review the profile tool permissions before enabling delegation.
- Android Termux/Hermes compatibility remains blocked until a supported package can be installed and background behavior verified on the OnePlus 9. Never bypass package signature checks or upstream compatibility warnings.

## Latest verified cloud CI
- Branch: `feature/hermes-integration-plan`
- Commit: `48c6dd2422606b68d77189de88c74f65ef44f825`
- Workflow run: https://github.com/nagulmirashaik786-coder/ULTRON-AI/actions/runs/49773765914
- Result: passed; setup-script syntax validation, unit tests and Android debug APK build completed successfully.
- This is cloud CI only, not physical-device verification.

## Not implemented or not yet verified
- Wake-word reliability/background/battery behavior on the OnePlus 9.
- No genuine crossfade transitions in current Media3 Composition sequence export; advanced multi-track editing and compositing are incomplete.
- YouTube/Instagram OAuth, channel management, analytics integration and publishing are incomplete.
- No autonomous cloud multi-agent execution until Termux/Hermes is installed, the setup script runs, and delegated run/status/cancel/approval flows pass live tests.
- Security module is not a professional penetration-testing suite.
- No iOS build exists.
- No physical OnePlus 9 tests yet: Hermes runtime, Media3 rendering, audio synchronization, microphone permission flow and lifecycle behavior remain unverified.

## Next engineering priorities
1. Install a supported official Termux/Hermes build only when the upstream Android compatibility gate permits it.
2. Run the 12-profile setup script and verify all profiles, plugin routing, API health and key entry in IGRIS.
3. Exercise real delegated runs, bounded concurrency, approval, cancellation, process restart and screen-off behavior on the OnePlus 9.
4. Pass cloud CI after every source change and report CI separately from device verification.
5. Continue Creator Studio reliability and expand automated coverage for media helpers and voice commands.
6. Implement official YouTube APIs only after owner approval and supported OAuth/account setup.
7. Expand safe security-learning labs with explicit scope, allowlists, rate limits, cancellation and audit history.

## Engineering and safety principles
- Never claim a feature works until built and tested; label CI-only vs device-tested.
- Never commit API keys, passwords, OAuth tokens or private credentials.
- Use official APIs and user-authorized access; do not bypass Android permissions, account security, platform protections, DRM or another person's privacy.
- Never pass secrets as CLI arguments or log them.
- Preserve fallback if optional services are missing, offline, timed out or killed.
- Publishing, account linking, paid services, destructive changes and sensitive actions require owner approval.
