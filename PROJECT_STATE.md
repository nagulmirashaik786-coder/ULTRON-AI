# ULTRON — Persistent Project State

This file is the source of truth for continuing ULTRON after a chat refresh or a new development session.

## Product goal
Build ULTRON as a native Android personal AI assistant for the owner's OnePlus 9 (Android 14), with a red-and-black interface, voice interaction, AI assistance, and creator tools.

## Owner requirements
- Native Android APK; do not replace with a website or PWA.
- Manage 5–10 YouTube channels after the owner connects and authorizes them.
- Support English, Telugu, and Hindi.
- Prefer a male voice.
- Include voice input and spoken responses; explore a wake phrase such as "Hey ULTRON" where Android permissions, foreground-service rules, battery use, and device support allow it.
- Help plan and create Shorts/Reels and long-form video drafts.
- Require explicit owner approval before publishing or uploading content.
- Improve the project incrementally: build, test, inspect errors, fix them, and add features.
- Keep costs at zero where practical; explain any unavoidable paid API/service requirement before depending on it.

## Current implementation
- Basic Android app module using Kotlin and Jetpack Compose.
- Red/black dashboard.
- Android speech-recognition intent for voice input.
- Android Text-to-Speech reply.
- Placeholder cards for AI assistant, YouTube channels, video studio, and approval queue.
- GitHub Actions workflow intended to build a debug APK.

## Repository
- Repository: https://github.com/nagulmirashaik786-coder/ULTRON-AI
- Default branch: main
- Application ID: com.ultron.ai

## Current status / next actions
1. Check the latest GitHub Actions run and fix any build failures.
2. Add Gradle wrapper files so builds are reproducible without relying on a globally installed Gradle version.
3. Test APK installation and voice interaction on the OnePlus 9.
4. Implement real AI-provider integration with secure key handling; never commit API keys or tokens.
5. Implement Google OAuth and YouTube Data API integration only after owner authorization.
6. Add video generation/editing pipeline and a review screen; keep publishing approval mandatory.
7. Add multilingual voice selection and investigate an opt-in, battery-aware wake-word foreground service.
8. Maintain this file whenever major features, decisions, or build status change.

## Engineering principles
- Do not claim a feature works until it has been built and tested.
- Do not store passwords, API keys, OAuth tokens, or private credentials in source code or public commits.
- Use official APIs and user-authorized access. Do not bypass Android permission prompts, account security, platform protections, or other people's privacy.
- No arbitrary product feature caps: design for extensibility and let the owner configure supported channel counts and workflows. Real limits imposed by device hardware, Android, APIs, quotas, costs, and law must be explained honestly.
- Preserve user control, especially for account connections, uploads, and publishing.

## Latest implementation update — 2026-12-14
- Cloud workflow `ULTRON Cloud Build and Self-Check` is enabled for feature-branch pushes, pull requests to main, and manual dispatch. It runs unit tests and a debug APK build, uploads test reports and APK artifacts, and creates a GitHub issue when the build job fails. Failure reporting is not automatic source-code repair.
- Latest confirmed successful cloud run before the Creator Studio changes: https://github.com/nagulmirashaik786-coder/ULTRON-AI/actions/runs/49341032834
- Creator Studio navigation now opens a real screen instead of returning to CORE.
- `CreatorStudioPanel.kt` adds Android document-picker import of a user-selected local video and an on-device VideoView preview. This is an initial import/preview milestone only; trimming, multi-clip editing, captions, music, voice-over, and export are not yet implemented.
- The new Creator Studio commits must pass a fresh cloud build before being considered verified. Physical OnePlus 9 testing remains outstanding.
