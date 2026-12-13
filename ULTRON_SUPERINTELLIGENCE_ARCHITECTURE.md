# ULTRON — Multi-Agent Operating Architecture

Status: **architecture specification / not yet implemented**  
Target: native Android command centre + modular orchestration core + isolated project-build workers.

This document translates the two owner-supplied ULTRON reference images into an implementable architecture. It extends the existing Kotlin/Jetpack Compose app, Groq-compatible brain, ElevenLabs voice, local memory/task commands and Creator Studio. It does not replace them.

## Product promise

The owner can describe an outcome in natural language — for example, "build me a website", "create an Android app", "make a business dashboard", or "research and prepare a content campaign" — and ULTRON should plan the work, choose tools/languages, create a project, run checks, diagnose failures, and return a reviewable result.

"Build anything" is a product ambition, not a claim of unlimited capability. Each job must state its supported scope, required tools, external dependencies, cost, permissions and verification. Unsupported or blocked steps must be reported honestly.

## Twelve-agent roster

The images name six departments and show Critic, Evolver and Guardian. They do not name all twelve agents. To make the stated twelve-agent system explicit, the following roster adds three inferred platform agents; these are proposed roles, not facts from the images.

### Platform / central intelligence (3)
1. **Planner & Router** — understands the request, breaks it into tasks, selects department agents, assigns dependencies and schedules bounded parallel work.
2. **Memory & Context** — retrieves approved project/user context, records decisions and lessons, and prevents repeated known mistakes. It does not train or alter the foundation model.
3. **Tool & Runtime Operator** — selects approved tools, manages isolated build jobs, checks tool availability and returns structured results. It cannot bypass Guardian policy.

### Six departments (6)
4. **Trading Desk Agent** — market research, strategy back-testing and portfolio analysis. Paper/simulated execution by default; live orders require explicit approval and a separately configured regulated broker integration.
5. **Content Studio Agent** — ideas, research, scripts, voice, visuals, editing plans and publishing-ready drafts. Publishing remains approval-gated.
6. **Business Operations Agent** — workflows, records, client updates, reporting, data transformation and task automation through authorized integrations.
7. **Software Development Agent** — requirements, architecture, UI, frontend/backend, Android/iOS, APIs, databases, tests, debugging, packaging and deployment preparation.
8. **Research & Intelligence Agent** — web/document research, source comparison, trend monitoring, evidence summaries and opportunity discovery.
9. **Growth Engine Agent** — audience research, SEO, campaign drafts, analytics and lead-generation workflows. Outreach and campaign launches require approval.

### Quality / safety / evolution (3)
10. **Critic** — independently reviews plans, generated artefacts, test output, factual claims, security and quality; identifies gaps and requests corrections.
11. **Evolver** — proposes improvements to prompts, tools, workflows and code based on verified failures and metrics; runs changes in a branch/test environment and submits a reviewable proposal.
12. **Guardian** — enforces permissions, secret handling, budget limits, data boundaries and approval gates. It can block an action; no agent can override it.

## Department routing and workflow

1. Receive a Telugu, English, Hindi or mixed-language request through text/voice.
2. Planner converts it into a typed job: goal, deliverables, constraints, acceptance tests, dependencies, risk and estimated cost.
3. Guardian checks permissions, budget and data access before any external or costly work.
4. Planner dispatches only the required specialist agents; independent tasks may run concurrently within device/server limits.
5. Tool & Runtime Operator runs tools in isolated workspaces and captures logs/artifacts.
6. Critic reviews results and executes acceptance checks. Failed checks go back to the responsible agent with evidence.
7. Evolver may propose a reusable fix; it never silently rewrites the live app or relaxes policy.
8. Owner receives a preview, test report, cost summary and clear Approve / Reject decision for consequential actions.
9. Approved actions are executed once, logged, and made auditable. Rejected actions remain blocked.

## Software Development Agent — universal project builder

The Software Development Agent should support project templates and language adapters rather than trying to execute arbitrary code inside the Android app process.

### Five first-class languages
1. **TypeScript / JavaScript** — websites, web apps, Node.js services, browser interfaces and cross-platform tooling.
2. **Python** — automation, APIs, data analysis, AI/ML workflows, scripts and backend services.
3. **Kotlin** — native Android apps and Android integrations; preserves ULTRON's own native stack.
4. **Swift** — native iOS/iPadOS apps and Apple-platform integrations.
5. **C++** — native performance-critical libraries, systems components, command-line tools and cross-platform native modules.

Web projects also require HTML/CSS, SQL and configuration formats; these are supported project technologies, not additional entries in the five-language core list. Add Java, C#, Go, Rust, Dart and other languages through versioned adapters when a real use case and verified toolchain exist.

### Project types
- Websites and progressive web apps.
- Android applications and libraries.
- iOS applications.
- Frontend/backend web applications and REST/GraphQL APIs.
- Databases, automation scripts, bots and command-line tools.
- Data dashboards, reports and internal business tools.
- Multi-service projects with Docker/CI configuration where supported.

### Required build pipeline
**Understand → Plan → Scaffold → Implement → Build → Test → Critique → Fix → Package → Preview → Owner approval → Deploy**

Every project must contain:
- A requirements file and generated project plan.
- A readable source tree and dependency manifest/lockfile.
- Automated unit/integration checks appropriate to the project.
- Build/test logs and a machine-readable result summary.
- A security/dependency scan where the toolchain supports it.
- A preview or installable artifact where possible.
- A rollback/recovery path for deployment.
- A record of language/runtime versions and external services.

### Execution architecture
- Android app: command UI, voice, approval controls, local notifications and job monitoring.
- Orchestration service: job graph, routing, queue, retries, cancellation, policy checks and audit events.
- Isolated build workers: one workspace/container per job, no access to Android app secrets, restricted network and resource/time limits.
- Artifact store: source archives, previews, APKs and test reports with owner-controlled retention.
- Tool adapters: Git, Gradle, Node/package managers, Python tooling, Xcode/macOS build workers when available, CMake and deployment providers.

A OnePlus 9 cannot reliably compile every platform/toolchain locally (notably iOS builds require Apple tooling). ULTRON must use an available authorized build worker or state that the requested artifact cannot be produced in the current environment. Do not pretend an iOS IPA or deployed website exists without a successful build/deployment result.

## Self-improvement loop

**Critic → Evolver → isolated test → Critic re-check → Guardian policy check → owner review → merge**

- Store symptom, exact error, root cause, fix, verification and regression test.
- Learn from project history and verified outcomes; do not claim autonomous model training.
- Changes to ULTRON source must be reviewable Git commits/PRs, never silent runtime self-modification.
- A proposed change must pass `./gradlew assembleDebug`, `./gradlew test`, and relevant language-specific checks before merge.
- Never weaken security, permissions, budget limits or approval requirements as an "improvement".

## Guardian hard gates

Explicit owner approval is required before spending/purchases, live trades, publishing/uploading, sending messages/outreach, submitting forms, deleting user data, changing accounts/permissions, or deploying to production. Credentials are stored separately from source, never printed in logs, and are passed only to the specific authorized integration that needs them. Read-only research and local draft generation may proceed within configured limits.

## Department dashboard

The ULTRON home screen should show six department cards, each with status, active jobs, last result and a clear open action. A central ULTRON activity view shows the job graph and agent hand-offs. Critic, Evolver and Guardian appear as system-wide quality/security services, not as extra department cards. Show truthful states: queued, running, waiting for approval, succeeded, failed, blocked and cancelled.

## Delivery phases

### Phase A — protect and stabilize existing work
- Preserve existing multilingual voice, Groq provider, encrypted key storage, memory/task features and Studio work.
- Resolve the currently failing FFmpegKitNext CI native build before claiming the branch is green.
- Verify both `./gradlew assembleDebug` and `./gradlew test`.

### Phase B — agent foundation
- Add typed agent/job contracts, Planner routing, Guardian policy engine, bounded job queue and audit log.
- Add deterministic tests for routing, cancellation, retries, approval gates and failure recovery.
- Add a dashboard showing actual agent/job status; do not create fake working buttons.

### Phase C — Software Development Agent
- Start with TypeScript/JavaScript and Python project templates, then Kotlin, Swift and C++ adapters.
- Add isolated build workers and artifact preview.
- Prove end-to-end by generating, building and testing a small website and a native Android sample.

### Phase D — remaining departments
- Add Business Ops, Research, Growth and Trading as capability-limited adapters.
- Keep live trading, outbound communications and publishing approval-gated.

### Phase E — self-improvement
- Connect Critic findings to regression tests and Evolver proposals.
- Add owner review and branch-based promotion.
- Measure actual success rate, build time, failure recurrence and cost.

## Current truth

This document is a target architecture. The existing repository already has a native Android app, voice/chat foundations and Creator Studio work. The twelve agents, universal project builder, five-language build workers and complete self-improvement loop are **not implemented by adding this document**. Implement them in small tested batches and update this status only from verified repository/CI evidence.
