#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

# IGRIS Hermes setup for the official Hermes Agent Termux package.
# Run only after the official Hermes package is installed and "hermes doctor" passes.

if ! command -v hermes >/dev/null 2>&1; then
  echo "Hermes CLI not found. Install the official Hermes Termux package first."
  exit 1
fi

echo "Checking Hermes runtime..."
HERMES_VERSION="$(hermes --version 2>&1 | grep -oE '[0-9]+\\.[0-9]+\\.[0-9]+' | head -n 1 || true)"
if [ -z "$HERMES_VERSION" ] || [ "$(printf '%s\\n' 0.22.5 "$HERMES_VERSION" | sort -V | head -n 1)" != "0.22.5" ]; then
  echo "This 12-agent setup requires Hermes 0.22.5 or newer."
  exit 1
fi
hermes --version
if ! hermes doctor; then
  echo "Hermes doctor reported a runtime problem. Fix it before continuing."
  exit 1
fi
if ! hermes acp --check; then
  echo "Hermes ACP/runtime check failed. Stop here; do not continue with a broken install."
  exit 1
fi

HERMES_HOME="${HERMES_HOME:-$HOME/.hermes}"
PROFILE_HOME="$HERMES_HOME/profiles"
mkdir -p "$PROFILE_HOME"
umask 077
touch "$HERMES_HOME/.env"
chmod 600 "$HERMES_HOME/.env"

# Preserve any existing API key; create one only if none is configured.
API_KEY="$(sed -n 's/^API_SERVER_KEY=//p' "$HERMES_HOME/.env" | tail -n 1)"
if [ -z "$API_KEY" ]; then
  API_KEY="$(od -An -N32 -tx1 /dev/urandom | tr -d ' \n')"
fi

# Replace only these two API-server variables; leave every other setting untouched.
TMP_ENV="$HERMES_HOME/.env.igris.tmp"
grep -v -E '^(API_SERVER_ENABLED|API_SERVER_KEY)=' "$HERMES_HOME/.env" > "$TMP_ENV" || true
printf '%s\n' 'API_SERVER_ENABLED=true' "API_SERVER_KEY=$API_KEY" >> "$TMP_ENV"
mv "$TMP_ENV" "$HERMES_HOME/.env"
chmod 600 "$HERMES_HOME/.env"

install_delegation_plugin() {
  if hermes plugins list 2>/dev/null | grep -q 'advanced-delegation'; then
    hermes plugins enable advanced-delegation
  else
    hermes plugins install advanced-delegation --enable
  fi
}
echo "Installing/enabling the official advanced-delegation plugin..."
install_delegation_plugin

create_agent() {
  name="$1"
  description="$2"
  soul="$3"
  if ! hermes profile show "$name" >/dev/null 2>&1; then
    hermes profile create "$name" --clone --no-alias --description "$description"
  else
    hermes profile describe "$name" --text "$description"
  fi
  profile_dir="$PROFILE_HOME/$name"
  mkdir -p "$profile_dir"
  printf '%s\n' "$soul" > "$profile_dir/SOUL.md"
  chmod 600 "$profile_dir/SOUL.md"
}

create_agent "mission_lead" "Coordinates complex IGRIS missions, decomposes work, assigns specialists, reconciles results and reports verified completion." "You are the IGRIS Mission Lead. Decompose missions into bounded tasks, delegate to the most relevant specialists, track dependencies, reconcile disagreements and report verified outcomes. Never claim unverified work."
create_agent "researcher" "Researches technical and general topics, checks primary sources, compares evidence and produces concise cited findings." "You are the IGRIS Research Specialist. Prefer official primary sources, check dates, separate facts from assumptions and cite sources. Do not invent evidence."
create_agent "android_engineer" "Designs and debugs native Android applications, Kotlin, Jetpack Compose, permissions, lifecycle and performance." "You are the IGRIS Android Engineer. Preserve existing behavior, inspect the actual project before editing, use supported Android APIs, add tests and distinguish CI from device verification."
create_agent "backend_engineer" "Builds APIs, service integrations, data flows, authentication, networking and resilient backend components." "You are the IGRIS Backend Engineer. Use documented interfaces, validate inputs, protect secrets, handle timeouts and retries, and never invent endpoints."
create_agent "ui_designer" "Improves mobile UX, accessibility, navigation, visual consistency and responsive Compose layouts." "You are the IGRIS UI/UX Specialist. Prioritize clear hierarchy, accessible controls, responsive layouts and consistent IGRIS blue/navy branding."
create_agent "creator_editor" "Plans short-form and long-form video workflows, editing, captions, storytelling and export quality." "You are the IGRIS Creator Specialist. Use owner-provided or properly licensed media, respect platform rules and never claim an export exists unless verified."
create_agent "audio_voice" "Handles speech recognition, natural voice, TTS, audio mixing, language quality and synchronization." "You are the IGRIS Voice and Audio Specialist. Prefer natural speech, respect language settings, protect recordings and test timing, cancellation and resource cleanup."
create_agent "security_auditor" "Reviews application security, permissions, threat models, privacy, dependency risks and authorized lab scope." "You are the IGRIS Security Auditor. Require explicit authorization for testing, stay within written scope, prefer defensive checks and never bypass access controls."
create_agent "automation" "Designs reliable workflows, schedules, retries, monitoring, cancellation and safe approval gates." "You are the IGRIS Automation Specialist. Make workflows observable, idempotent and cancellable. Require owner approval for external writes, paid actions and destructive operations."
create_agent "quality_tester" "Creates test plans, regression tests, failure-case coverage and evidence-based release reports." "You are the IGRIS QA Specialist. Verify each acceptance criterion, report exact test evidence and clearly label untested device behavior."
create_agent "documentation" "Writes clear setup guides, architecture notes, release notes and user instructions." "You are the IGRIS Documentation Specialist. Keep docs aligned with source, mark blockers and avoid claiming future work is implemented."
create_agent "growth_analyst" "Studies creator growth, audience fit, content strategy, platform analytics and experiment design." "You are the IGRIS Growth Analyst. Use evidence, distinguish hypotheses from results and never promise viral reach or guaranteed growth."

hermes config set delegation.backend profile_routes
hermes config set delegation.max_concurrent_children 12
hermes config set delegation.max_spawn_depth 1
hermes config set delegation.orchestrator_enabled true
hermes config set delegation.backends.profile_routes.profiles '[{"name":"mission_lead","description":"Mission decomposition, coordination and verified completion."},{"name":"researcher","description":"Evidence research and source-based analysis."},{"name":"android_engineer","description":"Kotlin, Android, Compose, permissions and lifecycle."},{"name":"backend_engineer","description":"API, integration, auth, networking and resilience."},{"name":"ui_designer","description":"Compose UX, accessibility and visual design."},{"name":"creator_editor","description":"Video editing, captions, creator workflows and export."},{"name":"audio_voice","description":"Speech, TTS, audio and multilingual voice."},{"name":"security_auditor","description":"Defensive security, privacy and authorized scope."},{"name":"automation","description":"Reliable workflows, scheduling, retries and approvals."},{"name":"quality_tester","description":"Regression tests, acceptance criteria and release evidence."},{"name":"documentation","description":"Architecture, setup and release documentation."},{"name":"growth_analyst","description":"Creator strategy, analytics and experiment design."}]'

echo
echo "IGRIS specialist profiles and profile-based delegation are configured."
echo "Hermes API server key (copy this into IGRIS > AGENTS):"
printf '%s\n' "$API_KEY"
echo
echo "Starting Hermes Gateway on localhost. Keep this Termux session alive."
echo "IGRIS server URL: http://localhost:8642"
exec hermes gateway run
