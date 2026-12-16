# IGIRIS — Persistent Project State

This document records verified repository state. Update it after material engineering changes.

## Product goal
Native Android personal AI assistant for OnePlus 9 / Android 14, with cool electric-blue and midnight-navy UI, English/Telugu/Hindi voice interaction, creator tools, and user-controlled automation.

## Owner requirements
- Native Android APK; no website/PWA replacement.
- Support multiple YouTube channels after owner-authorized account connection.
- English, Telugu, and Hindi; preferred male voice.
- Voice input and spoken replies; wake phrase only where Android foreground-service, battery, permission, and device constraints allow.
- Shorts/Reels and long-form video draft workflows.
- Explicit owner approval before publishing or uploading.
- Free-first architecture; explain unavoidable paid services before depending on them.
- Routine implementation decisions may be made independently; account linking, paid services, publishing, destructive actions, and sensitive permissions remain approval-gated.

## Repository and build
- Repository: https://github.com/nagulmirashaik786-coder/ULTRON-AI
- Active development branch: feature/hermes-integration-plan
- Default branch: main (do not merge or push to main without owner approval).
- Application ID: com.ultron.ai
- Kotlin + Jetpack Compose; compile/target SDK 35; min SDK 26; Java 17.
- Android beta version: 1.1 (versionCode 2).
- Media3 Transformer/effect/common 1.8.1.
- GitHub Actions workflow: .github/workflows/android.yml
- Workflow runs unit tests and assembleDebug, then uploads test reports and debug APK. This is cloud CI, not physical-device testing.

## Implemented in the Android project
- IGIRIS-branded cool-blue and midnight-navy dashboard and navigation for CORE, AI, TASKS, MEMORY, STUDIO, DOWNLOADS, plus agent/security destinations.
- Speech-recognition intent and Android Text-to-Speech foundation.
- Optional ElevenLabs text-to-speech integration with encrypted API-key storage using Android Keystore; requires the user's own ElevenLabs key and may incur provider charges. STOP cancels in-flight audio requests, and configured voice IDs are validated before being inserted into the provider URL.
- Hybrid AI/provider configuration foundation; provider credentials are not committed to source.
- User-initiated direct HTTP/HTTPS media URL downloads through Android DownloadManager, plus share-to-IGIRIS entry point. It does not extract protected social-media streams or bypass DRM/paywalls/platform restrictions.
- Creator Studio: local video import, preview/playback, timeline seek, single-clip trim, multi-clip queue/reordering, MP4 export pipeline, caption preview, SRT export, single-caption and timed-SRT caption burn-in, background music mix, original/music volume controls, AAC voice-over recording/preview/delete, and voice-over/music/video mix pipeline.
- Local specialist mission planner. This creates a proposed work plan; it is not a set of independently running cloud agents.
- Security-lab scope validation for a single hostname/IPv4 address and written authorization confirmation. This is a scope gate only; it does not run scans or exploits.

## Previously verified CI (2026-12-15)
- Branch: feature/hermes-integration-plan
- Commit: 0a6350462efd67c0c5e3c8bc52bb92418010b0cc
- Workflow run: https://github.com/nagulmirashaik786-coder/ULTRON-AI/actions/runs/49591597678
- Result: unit tests passed; debug APK build passed; test report and APK artifacts uploaded.
- APK artifact name: ULTRON-debug-apk
- Artifact ID: 16905855476 (18,933,265 bytes)
- Artifact expires: 2027-01-14.
- CI workflow now retries transient dependency/network failures (HTTP 429/502/503/504 and common connection timeouts) up to three attempts; deterministic code failures are not retried.
- The APK has not yet been installed or tested on the owner's OnePlus 9. Media3 export behavior, microphone permission flow, and actual device playback remain unverified on hardware.

## Latest CI and validation status (2026-12-16)\n- Agent coordinator display interpolation fix: commit 7a15f43293ae794a07f636bfac5b9bc785470fef; CI run 49727098334 completed successfully.\n- Agent planner unit tests strengthened: commit 3dcf3ef50197ab3ca6559d3d024a18528ff37ec8; CI run 49727352981 queued at last check.\n- The successful CI run validates the prior code revision; the latest test additions require their own CI pass.\n- IGIRIS branding and blue theme changes are committed on the active feature branch.\n\n## Important limitations / not yet complete
- No verified always-on wake-word service. Android background execution and battery restrictions must be addressed before claiming this.
- Voice-over currently mixes from the start of the export; timeline offset/synchronization UI is not implemented.
- Advanced timeline editing (per-clip trim, transitions, multi-track positioning) remains incomplete.
- Media3 rendering/mixing needs real-device validation.
- YouTube/Instagram account integrations and multi-channel management are not complete; no OAuth or publishing should be claimed.
- No fully autonomous multi-agent cloud execution; current orchestrator is a local planner.
- Security module is an authorized-scope validation screen only, not a professional penetration-testing suite.
- No iOS build exists; Android is the current target.
- Hermes is an optional external runtime concept, not embedded or guaranteed to run persistently on Android. Hybrid/local fallback must remain functional when Hermes is unavailable.

## Next engineering priorities
1. Add voice-over timeline offset/synchronization with tests and verify Media3 support before integrating.
2. Improve editor track controls and per-clip operations.
3. Add robust lifecycle/cancellation/error handling to voice generation and media export.
4. Validate all flows on OnePlus 9 Android 14; distinguish CI from device verification.
5. Implement authorized YouTube OAuth/API features only after owner approval.
6. Improve agent execution architecture without representing a planner as live agents.
7. Expand safe security-learning labs with explicit scope, allowlists, rate limits, cancellation, and audit history; never enable unauthorized attacks.

## Engineering and safety principles
- Never claim a feature works until built and tested; clearly label CI-only vs device-tested.
- Never commit API keys, passwords, OAuth tokens, or private credentials.
- Use official APIs and user-authorized access. Do not bypass Android permissions, account security, platform protections, DRM, or another person's privacy.
- Publishing, account linking, paid services, destructive changes, and sensitive actions require owner approval.
- Preserve a working fallback if optional cloud/runtime services are missing, offline, timed out, or killed.
