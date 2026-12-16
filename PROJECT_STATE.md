# IGRIS — Persistent Project State

This file records verified implementation state. It distinguishes source-code presence, cloud CI, and physical-device verification.

## Product goal and owner requirements
- Native Android app for OnePlus 9 / Android 14; no website/PWA replacement.
- Electric-blue and midnight-navy interface; English, Telugu, and Hindi voice interaction with a preferred natural male voice.
- Creator workflows for Shorts/Reels and long-form drafts, local media editing, captions, music and voice-over.
- Multiple YouTube channels only after owner-authorized account connection.
- Explicit owner approval before publishing, uploading, paid generation, destructive changes, account linking, or sensitive permissions.
- Free-first architecture; explain unavoidable paid services before relying on them.

## Repository and build
- Repository: https://github.com/nagulmirashaik786-coder/ULTRON-AI
- Active branch: feature/hermes-integration-plan. Do not merge or push to main without owner approval.
- Application ID: com.ultron.ai (legacy package identifier; do not rename package paths casually).
- Kotlin + Jetpack Compose; compile/target SDK 35; min SDK 26; Java 17.
- Android beta version 1.1 (versionCode 2).
- Media3 Transformer/effect/common 1.8.1.
- GitHub Actions runs unit tests and assembleDebug and uploads reports/APK. This is cloud CI, not device testing.

## Implemented source features
- IGRIS cool-blue/midnight-navy dashboard and navigation for CORE, AI, TASKS, MEMORY, STUDIO, DOWNLOADS, plus agent/security destinations.
- Android speech-recognition intent and Text-to-Speech foundation; optional ElevenLabs TTS with encrypted API-key storage, configured voice-ID validation, and STOP cancellation. ElevenLabs requires the owner's key and may incur usage charges. Android TTS fallback queues speech until initialization completes.
- English, Telugu-transliterated, and Hindi-transliterated local voice task commands (add, complete, delete, list, clear completed).
- Hybrid AI/provider configuration foundation; no provider credentials committed.
- User-initiated direct HTTP/HTTPS media downloads through Android DownloadManager and share-to-IGRIS entry point. Protected social-media streams, DRM, paywalls, and platform restrictions are not bypassed.
- Creator Studio: local video import and preview, play/pause and seek, single-clip trim/export, multi-clip queue/reordering, per-clip start/end trim, combined MP4 export through Media3, trimmed total-duration and clip-position timeline calculation, captions, SRT export, timed-caption burn-in, background music mix and volume controls, AAC voice-over recording/preview/delete, voice-over volume and configurable timeline offset.
- Local specialist mission planner creates a proposed plan; it is not a set of independently running cloud agents.
- Security-lab screen validates one hostname/IP and written authorization scope; it does not currently run scans or exploits.

## Latest verified cloud build (2026-12-16)
- Branch: feature/hermes-integration-plan
- Commit: f3ec078ab79a0938f43f51cf2415bfe2d9f3885a
- Workflow run: https://github.com/nagulmirashaik786-coder/ULTRON-AI/actions/runs/49734919709
- Result: unit tests passed; Android debug APK build passed; test reports and APK uploaded.
- APK artifact: IGRIS-debug-apk (artifact ID 16969459428; 18,949,689 bytes).
- This result includes the pure trimmed-timeline model correction. An earlier timeline test run failed; the subsequent branch head run above passed.
- The APK has not been installed or tested on the owner's OnePlus 9. Media3 rendering, export playback, audio synchronization, microphone permissions, and lifecycle behavior remain unverified on hardware.

## Not implemented or not yet verified
- No verified always-on wake-word foreground service.
- No genuine crossfade transitions in the multi-clip export. Media3 1.8.1 Composition sequences concatenate; official Media3 Composition documentation lists crossfading audio/video tracks as unsupported. Do not add a misleading crossfade control until a separate tested renderer supports it.
- Advanced multi-track editing and track compositing are incomplete.
- YouTube/Instagram OAuth, channel management, analytics integration, and publishing are not complete.
- No autonomous cloud multi-agent execution; current agent feature is a local planner.
- Security module is not a professional penetration-testing suite.
- No iOS build exists.
- Hermes is not embedded. It remains an optional external runtime concept; Android Termux reliability/background execution is a compatibility blocker. Keep HybridBrain/local fallback usable if Hermes is unavailable.

## Next engineering priorities
1. Improve Creator Studio lifecycle/cancellation/error handling and safe export progress feedback.
2. Add robust editor controls only where the rendering pipeline actually supports them; do not claim crossfade support with current Media3 Composition.
3. Continue test coverage for media helpers and voice command behavior.
4. Owner installs the CI APK on OnePlus 9 for hardware validation; report device tests separately from CI.
5. Implement YouTube APIs only after owner approval and supported OAuth/account setup.
6. Advance agent execution architecture without representing a planner as live agents.
7. Expand safe security-learning labs with explicit scope, allowlists, rate limits, cancellation, and audit history.

## Engineering and safety principles
- Never claim a feature works until built and tested; clearly label CI-only vs device-tested.
- Never commit API keys, passwords, OAuth tokens, or private credentials.
- Use official APIs and user-authorized access. Do not bypass Android permissions, account security, platform protections, DRM, or another person's privacy.
- Publishing, account linking, paid services, destructive changes, and sensitive actions require owner approval.
- Preserve a working fallback if optional cloud/runtime services are missing, offline, timed out, or killed.
