# ULTRON AI — Personal Command Intelligence

ULTRON is a user-controlled Android personal AI assistant project.

## Visual identity
- Distinctive dark robotic interface: near-black surfaces, blood-red energy core, precision HUD markings, restrained cool-metal accents.
- Mobile-first command centre with voice access, system activity, creator studio, channel control and settings.
- Avoid generic dashboard templates; the interface should feel like a unique robotic command system.

## Product mission
Build a capable assistant that helps its owner plan and execute useful work, coordinate multiple tasks, create content, and explore legitimate income opportunities. The owner remains in control of accounts, money, publishing and consequential actions.

## Continuous improvement loop
1. Detect failures and capture useful diagnostics.
2. Identify root causes rather than retrying blindly.
3. Propose a fix and make a focused change.
4. Run build/tests and verify the result.
5. Record the lesson and add a regression test where practical.
6. Review recurring failures and improve reliability.

## Engineering principles
- Modular architecture; separate UI, orchestration, memory, tools and integrations.
- Use bounded concurrency, queues, cancellation, retries with backoff and clear task status rather than claiming unlimited parallelism.
- Keep secrets out of source code; use secure storage and least-privilege permissions.
- Use explicit user approval before publishing content, spending money, or taking consequential external actions.
- Treat connected services' API quotas, Android background limits, device resources and network availability as real constraints.
- Never claim a feature, self-learning capability or build is complete until implemented and tested.

## Current prototype
- Native Android app using Kotlin and Jetpack Compose.
- Red robotic command interface and core interaction.
- Basic Android speech recognition hand-off and text-to-speech response.
- Voice input language can be selected as English (India), Telugu (India), or Hindi (India); online AI replies follow the selected language unless the user requests another language. ElevenLabs voice output depends on the configured voice's multilingual support.
- Creator Studio now has a native script-drafting screen for Shorts and long-form formats. It calls the configured Groq-compatible provider, saves generated scripts locally, and clearly labels the remaining video pipeline as not connected. Channel controls remain placeholders.
- Hybrid brain foundation: local help/time/date/remember/recall commands plus an optional OpenAI-compatible HTTPS chat provider. Provider API keys are encrypted at rest with Android Keystore AES-GCM.
- The online provider is not configured by default; the owner must supply a provider endpoint, model and API key. Provider pricing, quotas and model availability are controlled by that provider.
- Chat context is currently per request; cross-session conversational history, autonomous model training and self-modifying code are not implemented.
- User-approved memory notes are stored locally on the device, can be recalled or individually forgotten, and are included as context in online AI requests when relevant. They do not fine-tune or train the model.
- Chat history is persisted locally and the most recent turns are sent as conversation context to the online provider.

## Next milestones
1. Refine the unique robotic interface and verify APK build.
2. Add local task history and persistent user-approved memory.
3. Add a reliable task queue and multi-task status centre.
4. Expand the hybrid brain with conversation history, tests and safe tool orchestration.
5. Add creator workflows and platform OAuth integrations.
6. Add income-support workflows with user approval and transparent results.

## Build
The GitHub Actions workflow builds a debug APK. A successful build is not proof that every planned feature is implemented.


## Natural voice engine
- Optional ElevenLabs text-to-speech integration for natural, expressive speech.
- Configure an ElevenLabs API key and voice ID in AI Settings; the key is encrypted at rest with Android Keystore AES-GCM.
- Speech uses the Eleven v3 model. If settings are absent or the network/API fails, ULTRON falls back to Android's built-in speech engine.
- Select an original voice available to your account; this does not clone or impersonate a film actor.
- ElevenLabs usage is metered and plan-dependent. Check your account quota and terms before regular use.


## Studio core — first implementation batch

- Added a platform-independent `studio-core` Kotlin/JVM module for Studio orchestration.
- The pipeline records each generation state and stops at `AWAITING_APPROVAL`; preparation never invokes the publisher.
- Publishing is only reachable through the explicit `StudioPipeline.approve(jobId)` method. Rejected drafts cannot be approved.
- Per-video budget estimates are checked before any provider is called. The current value is an estimate supplied by the caller, not a provider invoice or guaranteed final cost.
- Automated JVM tests cover the approval gate, rejection, budget enforcement and generation failure handling.
- This is the orchestration foundation only. Android Room persistence, live Groq/ElevenLabs/visual-source adapters, video assembly, Studio UI, YouTube OAuth and a real end-to-end video are not yet implemented or verified.


## Creator Studio — visible UI phase
- The STUDIO tab now opens a native Jetpack Compose Creator Lab instead of returning to CORE.
- Users can enter a topic, choose Shorts or long-form, generate a structured script through the existing configured Groq-compatible provider, and keep the result in local app preferences.
- Script generation is not video generation. Visual retrieval, voice-over export, video assembly, preview, and publishing are not yet connected; the screen states this explicitly.
- No content is uploaded or published by this phase.


## Studio core — Shorts-first orchestration update
- The Android app now depends on the pure Kotlin `:studio-core` module.
- Studio orchestration uses Kotlin coroutines; provider retry delays are injectable for deterministic tests.
- Shorts are the default: vertical 9:16, 45 seconds by default, constrained to 30–60 seconds. Landscape long-form remains an explicit option.
- Each generated script carries exactly three hook options. Hooks are constrained to six words, the first hook is selected by default, and changing the hook regenerates voice audio and the assembled draft before approval.
- Word-by-word caption timing cues are passed to the video assembler contract. This is a contract only; a real FFmpeg burn-in implementation is not yet connected.
- Per-channel daily and weekly creation caps and normalized exact-topic deduplication are enforced by the pipeline.
- The existing in-memory store is still used. Daily/weekly caps and deduplication therefore reset when the app process/data is reset; Room persistence is still required for durable enforcement.
- Provider contracts remain abstractions. Live Groq and ElevenLabs adapters, trend radar, stock-media retrieval, FFmpeg assembly, Room, and YouTube OAuth publishing are not yet implemented or live-tested.
- The five original pipeline checks were expanded with tests for Shorts defaults, long-form, three hooks, hook replacement, timed caption cues, channel caps, deduplication, and injectable retry delay.


## Persistent Studio jobs and review hooks
- Studio provider and job-store interfaces are coroutine-native.
- Android app includes a Room-backed `studio_jobs` store with channel/time indexing; the Studio pipeline can use it for durable job history and quota enforcement.
- Studio script review includes a three-option hook picker. The core pipeline regenerates TTS and reassembles when a hook is changed.
- The Studio UI still generates a script only. It does not yet invoke the full StudioPipeline, so hook selection in the current UI is a script-review selection, not a rendered-video re-render.


## ULTRON multi-agent and universal project-builder target

See [ULTRON_SUPERINTELLIGENCE_ARCHITECTURE.md](ULTRON_SUPERINTELLIGENCE_ARCHITECTURE.md) for the full design derived from the supplied reference images.

- Target architecture: twelve agents across six departments, plus central planning/context/runtime services and the Critic, Evolver and Guardian quality/safety loop.
- Software Development Agent target: build websites, web apps, Android/iOS apps, APIs, automation, dashboards and other supported software projects.
- First-class languages: TypeScript/JavaScript, Python, Kotlin, Swift and C++; HTML/CSS, SQL and project configuration are supporting technologies.
- Project generation must use isolated build workers, automated tests, build logs and artifact previews; unsupported toolchains must be reported honestly.
- This is a documented target, not a claim that all twelve agents or language toolchains are already implemented.
