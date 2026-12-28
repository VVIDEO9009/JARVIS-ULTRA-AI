# JARVIS ULTRA AI — Architecture

यह repository एक modular foundation है, finished all-capability assistant नहीं।

## Modules
- Android shell: chat UI, Hindi speech recognition hand-off, Android TextToSpeech, local notes/tasks/history.
- Backend: FastAPI service with health, memory, agent planning, document extraction, limited DuckDuckGo Instant Answer search, chat provider gate.
- AI provider gate: `AI_PROVIDER=disabled` default. API keys केवल private backend environment में; APK में कभी नहीं।
- GitHub Actions: debug APK build and artifact upload.

## Planned modules (interfaces to be implemented in later milestones)
- Provider adapters (OpenAI-compatible, Anthropic-compatible, local model gateway)
- Vision/image and video understanding
- Calendar/reminders with Android runtime permissions
- Android automation through explicit user-approved intents/accessibility flows
- User authentication, per-user database isolation, encrypted secrets, audit logs, rate limits
- Background agent orchestration and human approval checkpoints

## Important limitations
- The Android app currently does not call the backend yet.
- The backend is a scaffold; DuckDuckGo Instant Answer is not comprehensive web search.
- The agent endpoint only creates a safe draft plan; it does not execute actions.
- No API provider is enabled and no billing is configured.
- Do not deploy publicly without authentication, rate limits, HTTPS, secure storage and privacy review.
