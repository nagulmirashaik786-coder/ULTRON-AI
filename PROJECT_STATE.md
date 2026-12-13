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
- Added a pure Kotlin/JVM `:studio-core` module and linked it as an app dependency.
- Added provider contracts for script generation, TTS, visual assets, assembly and publishing.
- Added a stateful pipeline that records generation steps and stops at AWAITING_APPROVAL.
- Added a single publishing gate: only `approve(jobId)` can call the publisher; rejection cannot later be approved.
- Added an estimate-vs-budget guard before provider work.
- Added JVM tests for approval gating, rejection, budget enforcement and failure recording.
- Added kotlinx-coroutines-core and made pipeline operations suspendable with a Mutex; retry backoff uses injected `sleeper = { delay(it) }`.
- Added Shorts-first defaults (9:16, 45 seconds; allowed 30–60 seconds) and explicit 16:9 long-form support.
- Added exactly three short hook variants, default hook selection, and hook replacement that regenerates voice audio and the assembled draft before approval.
- Added word-by-word caption timing cue generation and passed cues to the assembler interface. This does not mean subtitles are yet burned into an actual video.
- Added per-channel daily/weekly caps and normalized exact-topic deduplication.
- Added tests for the new core behavior; build/test verification is pending the current Actions run.
- Native Studio screen is now implemented: topic input, Shorts/long-form selection, Groq-backed structured script generation, local draft persistence, status feedback, and explicit phase limitations.
- Still not implemented: Room persistence (current in-memory cap/dedup state is not durable), real Groq/ElevenLabs adapters into the pipeline, India trend radar, stock visual provider, FFmpeg subtitle burn-in and video assembly, rendered preview, YouTube OAuth/upload adapter, actual end-to-end video.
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


## Batch 1 latest implementation notes
- Missing repository instruction files: `CLAUDE.md` and `studio-core/README.md` were checked on both the active branch and `main`; neither exists. Do not claim these were read.
- The current source is the ground truth: the prior module contained five tests, not the stated 29 passing checks.
- Core update commits: `95ae3a4031d773aab6b498e023414dfe792aa128` (coroutines), `3bb48ba302300f4b513fcdd704837386fd11adcf` (pipeline), `af2263930e9a40c1832bbab529fcfb570bf6a511` (new tests), `b5001d64f85885d9c43d79c4a3cb13214c06894b` (app module dependency).
- Do not mark Batch 1 complete until a real Short is produced and saved at AWAITING_APPROVAL, with build and tests green.


## Latest Batch 1 work
- Added repository engineering instructions in `CLAUDE.md` and module architecture notes in `studio-core/README.md`; both were missing from the inspected branches and were created from the owner directive and actual module state.
- Converted Studio providers and job-store methods to suspend functions to support coroutine-native Android/Room adapters.
- Added Room entity, DAO, database and `RoomStudioJobStore` implementation in `app/src/main/java/com/ultron/ai/studio/StudioRoomStore.kt`.
- Added hook-options UI selection and persistence in the Studio screen. The UI does not yet run the full StudioPipeline or render a video.
- Latest code commit before this documentation update: `01660bc3ce1b35e3832d2accafc97b87cd8f6083`.
- Build/test is not yet green for the latest commits; earlier failed runs identified suspend persistence method-reference errors, which were corrected in `01660bc3...`. Verify the new commit's CI before proceeding.


## 2026-12-13 — Multi-agent / universal builder architecture

- Added `ULTRON_SUPERINTELLIGENCE_ARCHITECTURE.md` based on the owner's two reference images.
- Defined a 12-agent target: Planner & Router, Memory & Context, Tool & Runtime Operator; six department agents (Trading, Content, Business Ops, Software Development, Research & Intelligence, Growth); Critic, Evolver and Guardian.
- The three platform agents are inferred roles to reconcile the images' "12 AI agents" label with the six departments and three named control agents. They are explicitly documented as design additions, not source-image facts.
- Defined the Software Development Agent's five first-class languages: TypeScript/JavaScript, Python, Kotlin, Swift and C++; HTML/CSS and SQL remain supporting technologies.
- Specified isolated build workers, project templates, build/test/critique/fix/package/preview workflow, audit trails and approval gates.
- Updated README with a link and truthful implementation status. This is architecture documentation only; the twelve agents and universal builder are not implemented yet.
- Existing work to preserve: Kotlin/Compose Android app, Groq `openai/gpt-oss-120b` integration, ElevenLabs voice `ad2kkdXwJyixqq7Ihim7` using `eleven_v3`, encrypted Android Keystore credential storage, multilingual voice, local memory/task features and Creator Studio work.
- Current feature branch head before this architecture update: `1772caee4f931b1c6c300fa098f11c9b6444e8cb`.
- CI run `49065312455` failed before Gradle build/test. The earliest failure is in the FFmpegKitNext native build: the Freetype `apinames` executable exits with `GLIBC_PRIVATE: __nptl_change_stack_perm` symbol lookup error. Gradle setup, `assembleDebug` and `test` were skipped. Fix this environment/toolchain mismatch before treating the branch as verified.
- The next coding batch must first fix/re-run CI and preserve the existing Studio gate. Do not start the twelve-agent implementation by replacing the current app or Studio code.
