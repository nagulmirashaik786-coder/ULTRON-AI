# ULTRON Engineering Directive

This repository builds ULTRON, a single-owner native Android assistant for a creator in India.

## Stack and target
- Native Android, Kotlin, Jetpack Compose.
- OnePlus 9, Android 14; AMOLED-friendly true-black/deep-red visual language.
- Preserve existing Groq chat, ElevenLabs voice, multilingual input, tasks and local memory.

## Non-negotiable engineering rules
1. Inspect the current repository and relevant files before editing. Preserve working features.
2. Work in small batches. A batch is complete only when `./gradlew assembleDebug` and `./gradlew test` both pass.
3. Read build/test errors, fix them, and rerun both commands until green.
4. Never claim a feature works unless it has been run or tested. State when something is built but not device-tested.
5. Make technical choices independently unless they require spending, publishing, or a credential the owner has not supplied.
6. Commit each batch with a clear message and update `README.md` plus `PROJECT_STATE.md`.
7. Do not add fake controls. Hide unimplemented controls or label them clearly as coming soon.
8. Never hardcode, log, commit, or ask again for credentials already configured.
9. Never change production code autonomously at runtime. All code changes go through Git, tests and review.
10. Preserve existing tests; add regression tests for new pipeline behavior.

## Product experience
- Premium command-centre interface; not a generic chatbot.
- Home/core, Voice, Tasks, Memory, Studio and Settings screens.
- English, Telugu and Hindi, including mixed-language speech when supported by STT.
- Haptics for listening, thinking, completion and errors.
- Personality modes: Chill Friend (default), Hype Coach and Strict Mentor.
- Natural concise code-mixed conversation. Speak only when asked, plus one optional daily brief that can be disabled.
- User-selectable accent colour in Settings.

## Studio safety rules
- Autonomous topic selection and video preparation are allowed.
- Upload, delete, edit, publish, comment, purchase, spend or submit only after an explicit owner approval tap.
- Every job has a budget cap and fails safely when over budget.
- Deduplicate topics; prefer original angles over volume.
- Never invent statistics or quotations. Mark claims requiring verification.
- Respect media rights and preserve source/license attribution.
- Use YouTube synthetic/altered-content disclosure when applicable.
- Keep an audit trail of consequential actions.

## Batch order
1. Shorts-first Studio core and a real draft ending at AWAITING_APPROVAL.
2. Streaming voice loop, barge-in, echo cancellation and measured latency.
3. Secure credential proxy; interim Android Keystore storage.
4. Room-backed memory and feedback/learning records (never claim model training).
5. WorkManager task engine.
6. Official Android device integration and share-sheet capture.
7. Creator/business tools with explicit approval for every external action.

Do not start Batch 2 until Batch 1 has produced one real Short and saved it at AWAITING_APPROVAL.

## Explicit exclusions
- No SMS or UPI/bank-message reading.
- No Accessibility-Service automation.
- No unapproved publishing or channel changes.
- No XP/levels or constant engagement notifications.
- No guaranteed-income claims.
