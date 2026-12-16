# IGRIS — Personal Command Intelligence

IGRIS is a user-controlled native Android assistant and creator-workflow project for the OnePlus 9.

## Product direction
- Electric-blue and midnight-navy Android interface.
- English, Telugu and Hindi voice interaction.
- Hybrid local/online AI with encrypted provider-key storage.
- Local Creator Studio for video editing and export.
- User-initiated direct-media downloads.
- Specialist mission planning and an authorised-security scope gate.
- Owner approval before publishing, account linking, paid actions, destructive changes or sensitive permissions.

## Implemented Android features
- Kotlin + Jetpack Compose native application.
- Speech-recognition hand-off and Android Text-to-Speech fallback.
- Optional ElevenLabs speech generation with encrypted key storage, voice-ID validation and STOP cancellation. Requires the owner's own API key and may incur usage charges.
- User-controlled “Hey IGRIS” wake-word foreground-service source; real-device reliability and battery behavior remain unverified.
- English, Telugu-transliterated and Hindi-transliterated offline task commands.
- Hybrid AI/provider configuration; online access requires user-supplied credentials.
- Creator Studio: local video import/preview, seeking, single-clip trim/export, ordered multi-clip queue, per-clip trim ranges, sequential MP4 export, caption preview, SRT export, timed-caption burn-in, music mixing, AAC voice-over recording/preview/deletion, independent audio volumes and voice-over timeline offset.
- Direct HTTP/HTTPS media downloads through Android DownloadManager.
- Local specialist work-plan generation; this is not a fleet of independently executing cloud agents.
- Security scope validation for a single hostname/IPv4 address and declared permission; no scan or exploit is run.
- Hermes Gateway API client source with health/capability checks, run submission/status, cancellation and explicit approval controls. It requires a separately installed and running Hermes API server; no live runtime connection has been verified.

## Not yet complete / limitations
- Hermes runtime is not embedded in the APK and the 12-agent provisioning script has not been run on the OnePlus 9. Android Termux/Hermes compatibility remains a hard gate.
- Advanced multi-track editing and genuine crossfade transitions are not implemented. Current Media3 Composition sequence export concatenates clips.
- YouTube/Instagram OAuth, channel analytics, channel management and publishing are not implemented.
- No iOS build exists.
- Protected social-media streams, DRM, paywalls and platform download restrictions are not bypassed.

## Build and verification
GitHub Actions workflow: `.github/workflows/android.yml`

The workflow runs shell syntax validation for the Hermes setup script, unit tests and `assembleDebug`, then uploads test reports and the debug APK. It retries transient dependency/network failures, not deterministic code failures.

Latest verified cloud build:
- Branch: `feature/hermes-integration-plan`
- Commit: `48c6dd2422606b68d77189de88c74f65ef44f825`
- Workflow run: https://github.com/nagulmirashaik786-coder/ULTRON-AI/actions/runs/49773765914
- Result: passed (script syntax validation, unit tests and Android debug APK build).

Cloud CI is not physical-device testing. Hermes has not been run on the OnePlus 9; wake-word behavior, media rendering/playback, audio sync, microphone permissions and Android lifecycle behavior still require on-device checks.

All development remains on `feature/hermes-integration-plan`. Do not merge to `main` without owner approval.

## Engineering principles
- Distinguish source implementation, cloud CI and physical-device verification.
- Never commit API keys, passwords or OAuth tokens.
- Use official APIs and user-authorized access.
- Preserve local fallback when optional services are unavailable.
- Use cancellation, bounded retries, clear status and regression tests.
- Require owner approval for account linking, paid services, publishing, destructive changes and sensitive actions.
