# Studio Core

A platform-independent Kotlin module for ULTRON's creator workflow. Android adapters live in the app module; orchestration and policy belong here.

## Current contracts
- `LlmProvider`: creates a script body and exactly three short hook options.
- `TtsProvider`: returns a local audio file path.
- `VisualProvider`: returns local visual asset paths.
- `VideoAssembler`: receives format, duration, audio, visuals and word-by-word caption timing cues; returns a local video path.
- `VideoPublisher`: invoked only by the pipeline's explicit approval path.
- `StudioJobStore`: suspendable persistence interface. Android Room implementation is in the app module; in-memory implementation is for tests only.

All provider and store operations are coroutine-native. Retry backoff is controlled through the injectable `sleeper` parameter (default: `{ delay(it) }`) so tests can avoid real waiting.

## Shorts-first rules
- Default format: `SHORT`, vertical `9:16`, 45 seconds.
- Shorts duration is restricted to 30–60 seconds.
- Long-form remains explicit, landscape `16:9`, 61–3600 seconds.
- Each script has exactly three hook options. A hook is limited to six words as a conservative first-two-seconds constraint.
- Hook 0 is selected by default. Changing a hook regenerates TTS and reassembles the draft before approval.
- Word-by-word caption timing cues are generated and passed to the assembler. They are not burned into video until a real assembler implements that contract.

## Safety and policy
- `prepare` never publishes.
- `approve(jobId)` is the only publishing path and only accepts `AWAITING_APPROVAL`.
- `reject(jobId)` permanently rejects that draft.
- Per-video budget is checked before provider work. Current cost values are estimates, not invoices.
- Per-channel daily and weekly caps are checked against stored job history.
- Exact normalized duplicate topics are blocked per channel.
- A durable Room store is required in production so caps and deduplication survive process death/reinstall.

## Known implementation gaps
The module defines orchestration contracts and tested policy, not a complete video-production service. Live Groq/ElevenLabs adapters, official India trend retrieval, licensed stock asset retrieval, actual caption burn-in/video rendering, durable production audit log, YouTube OAuth/upload and a real end-to-end Short must be implemented and verified before Batch 1 is complete.

## Tests
The JVM test suite covers Shorts defaults, long-form option, hook validation and replacement, caption cue hand-off, daily/weekly caps, channel scoping, topic deduplication, provider/assembler retries, budget checks, approval gating, rejection and failed generation.
