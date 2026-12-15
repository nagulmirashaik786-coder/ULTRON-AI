# ULTRON AI — Personal Command Intelligence

ULTRON is a user-controlled native Android personal AI assistant and creator-workflow project.

## Product direction
- Dark red/black robotic command interface.
- English, Telugu, and Hindi interaction foundation.
- Voice input, Android text-to-speech, and optional ElevenLabs speech.
- Hybrid local/online AI foundation with encrypted provider-key storage.
- Creator Studio for local video editing and export.
- User-initiated direct media downloads.
- Local specialist mission planning and an authorized-security scope gate.
- Explicit owner approval before publishing, account linking, paid actions, or other consequential external operations.

## Current Android implementation
- Kotlin + Jetpack Compose Android application.
- Speech-recognition hand-off and Android Text-to-Speech.
- Optional ElevenLabs v3 speech generation; requires the owner's own API key and may incur usage charges. STOP cancels an in-flight voice request, and voice IDs are validated before building the provider URL.
- Hybrid AI/provider configuration foundation; online provider access requires user-supplied configuration.
- Creator Studio includes local video import/preview, timeline seek, clip queue/reordering, trim/export pipelines, captions and timed SRT export, background music mixing, AAC voice-over recording/preview, and combined export pipeline.
- Media downloader accepts user-entered or shared direct HTTP/HTTPS media links using Android DownloadManager.
- Agent screen currently creates a local specialist work plan; it does not start autonomous independent cloud agents.
- Security screen validates one explicitly authorized hostname/IPv4 scope; it does not perform scans, exploitation, or penetration tests.

## Important limitations
- Protected Instagram/YouTube pages are not extracted; no DRM, paywall, login, or platform-protection bypass.
- No always-on wake-word service is verified yet.
- Voice-over export currently starts at the beginning; timeline offset controls are not implemented.
- Advanced multi-track editing, transitions, and per-clip trim controls remain future work.
- YouTube/Instagram OAuth, channel management, and publishing integrations are not complete.
- Hermes is an optional external runtime concept, not an embedded always-on Android service.
- No iOS build exists.
- Media3 rendering, microphone flows, and playback have not yet been verified on a physical OnePlus 9. Cloud CI success is not device testing.

## Build and verification
GitHub Actions workflow: `.github/workflows/android.yml`

The workflow runs unit tests and builds a debug APK, then uploads test reports and the APK artifact. Transient dependency/network failures are retried up to three times; deterministic build/test failures are not retried.

Latest confirmed successful CI:
- Android beta: `1.1` (version code `2`)
- Commit: `96d42e3f272821259e564b1d9b6b2b812cd7b491`
- Run: https://github.com/nagulmirashaik786-coder/ULTRON-AI/actions/runs/49591597678
- APK artifact: `ULTRON-debug-apk` (artifact ID `16905855476`, expires 2027-01-14)

The latest changes are on `feature/hermes-integration-plan`. Check the Actions page for the result of the newest commit before installing an APK. Do not merge to `main` without owner approval.

## Engineering principles
- Never claim a feature works until built and tested; label CI-only and device-tested status separately.
- Keep API keys, passwords, and OAuth tokens out of source control.
- Use official APIs and user-authorized access.
- Preserve local fallback when optional cloud services are missing, offline, timed out, or stopped.
- Use cancellation, bounded retries, clear status, and regression tests.
- Require owner approval for account linking, paid services, publishing, destructive changes, and sensitive actions.
