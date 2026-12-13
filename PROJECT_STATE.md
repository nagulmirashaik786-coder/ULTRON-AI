# ULTRON — Persistent Project State

This file is the source of truth for continuing ULTRON after a chat refresh or a new development session.

## Product goal
Build ULTRON as a user-controlled native Android personal AI assistant for OnePlus 9 / Android 14, with a distinctive black/deep-red command interface, natural multilingual voice, reliable task orchestration, persistent user-approved memory and a creator Studio.

## Owner requirements
- Native Android APK; do not replace with a website or PWA.
- English, Telugu and Hindi voice interaction; preserve existing working language selection.
- Preserve existing Groq chat, ElevenLabs voice, local memory and task commands.
- Creator Studio should prepare Shorts/long-form drafts and require explicit approval before upload or publishing.
- No spending, purchases, account submissions, uploads or deletion without explicit approval.
- Keep costs at zero where practical; clearly disclose paid APIs, quotas and estimated costs.
- Preserve working features and test each batch. Never claim unverified functionality.

## Current repository
- Repository: https://github.com/nagulmirashaik786-coder/ULTRON-AI
- Default branch: main
- Active Studio work branch: feature/studio-core-foundation
- Application ID: com.ultron.ai
- Android app: Kotlin + Jetpack Compose, compile/target SDK 35, min SDK 26, Java 17.
- Current repository does not contain the previously described `studio-core/` source or its claimed 29 checks. The new module is being created from the documented requirements; do not represent it as recovered source.

## Existing app functionality (preserve)
- Groq-compatible chat provider with Android Keystore AES-GCM encrypted local key storage.
- ElevenLabs speech output integration with an explicit voice ID and interruptible playback.
- English (India), Telugu (India) and Hindi (India) speech-language selection.
- Local notes and recent conversation history.
- Local voice task commands (add, complete, delete and list).
- Existing Compose dashboard and AI settings.

## Studio implementation status
- Added a pure Kotlin/JVM `:studio-core` module.
- Added provider contracts for script generation, TTS, visual assets, assembly and publishing.
- Added a stateful pipeline that records generation steps and stops at AWAITING_APPROVAL.
- Added a single publishing gate: only `approve(jobId)` can call the publisher; rejection cannot later be approved.
- Added an estimate-vs-budget guard before provider work.
- Added JVM tests for approval gating, rejection, budget enforcement and failure recording.
- Native Studio screen is now implemented: topic input, Shorts/long-form selection, Groq-backed structured script generation, local draft persistence, status feedback, and explicit phase limitations.
- Still not implemented: Room persistence for Studio jobs, dedicated provider adapters, real visual asset retrieval, generated voice-over files, on-device video assembly, rendered preview, YouTube OAuth/upload adapter, actual end-to-end video.
- Do not start Batch 2 until a real Studio video has been generated and is waiting at AWAITING_APPROVAL.

## Build and verification
- Existing GitHub Actions workflow used a globally installed Gradle 8.9; the repository did not contain Gradlew wrapper files.
- The Studio branch workflow now generates a Gradle 8.9 wrapper in CI and runs `./gradlew assembleDebug` and `./gradlew test`.
- The visible Studio UI is focused in its own tab; latest UI commit is `45a304c2cbed8a9bfb330677f83e371f516ddf5f`. Build/test status must be checked in GitHub Actions; do not call this batch verified until both commands pass.
- Physical OnePlus 9 testing has not been performed in this development session.

## Engineering rules
1. Inspect before changing; preserve working code.
2. Batch changes; a batch is complete only after assembleDebug and test both pass.
3. Read and fix failures before reporting completion.
4. Clearly separate built, tested, device-tested and live-service-tested.
5. No fake UI actions or silent provider fallbacks.
6. Never hardcode, log or commit credentials. Use explicit approval for consequential external actions.
7. Update this file and README after every batch; commit each completed batch.
8. Never modify production code autonomously at runtime; changes go through version control and tests.
