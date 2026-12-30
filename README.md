# Shadow Core

**Shadow Core** is an original, clean-room Android project: a Kotlin + Jetpack Compose
voice assistant with an on-device coding agent, floating-orb control and a
privacy-first local data layer.

It is *inspired by* the general **concepts** of voice assistants and on-device coding
agents — nothing more. This is a ground-up build: **no code, assets, strings, icons or
UI design have been copied from, or shared with, any existing or commercial
application.** Every source file, resource and piece of artwork in this repository was
written specifically for Shadow Core.

## What's inside

- **Voice** — a configurable wake phrase spotted on-device, a foreground service with a
  floating orb overlay, and live duplex conversations over Google's **Gemini Live API**
  (`BidiGenerateContent` WebSocket). Barge-in while the assistant speaks, platform echo
  cancellation, and an on-device Room history of recent turns. Voice persona
  (male/female/neutral) and language (English/Hindi/Hinglish) are set in the app.
- **Automation** — an AccessibilityService that reads the generic screen tree and can
  tap/type/scroll by visible text or coordinates, open apps, and reply to
  notifications. It works with any app's visible controls, never targets one app's
  private UI, and every SEND/PAY/DELETE-class action first requires an explicit
  confirmation dialog. All actions land in a reviewable history screen.
- **Builder** — a chat-style "run tool / show output" screen that launches your own
  coding CLIs inside **Termux** through its official RUN_COMMAND bridge — OpenCode,
  and optionally Claude Code, Codex, REA or Craft Anything if you install and sign
  into them yourself. Shadow Core never bundles, patches or bypasses any tool's own
  licensing; it only shells out, exactly like a terminal.
- **Connectors** — OAuth 2.0 (PKCE where supported) for GitHub, Google Drive and
  Notion, plus a Telegram bot-token connector. **You register your own OAuth apps**
  and paste your own client id (and secret, where required) in Settings; nothing
  shared or hardcoded ships with the app.
- **Memory** — facts you ask the assistant to remember, stored in an
  **SQLCipher-encrypted** database, with a Memories screen to view/delete entries and
  export/backup-to-Drive.
- **Local entitlement** — Shadow Core's own licensing layer (Room table: trial days /
  unlocked). It only ever gates features built into this app — never anything
  belonging to a third-party tool you install separately. Unlock codes are validated
  locally with an original checksum; no third-party licence checks are involved.
- **Privacy** — no analytics SDKs, no crash reporting, no chat content off-device.
  AI-provider API keys are supplied by the user in Settings (encrypted at rest) and
  are never shipped or proxied.

## Modules

| Module | Purpose |
| --- | --- |
| `app/` | Compose application shell: home, voice settings, automation gate, builder chat, connectors, memories, settings |
| `core/voice/` | Wake-word spotting, orb overlay, Gemini Live duplex session, voice turn history |
| `core/automation/` | Accessibility service, notification listener, action policy + confirmation flow, action history |
| `core/agent/` | Termux bridge, opt-in CLI registry, builder chat session |
| `core/connectors/` | OAuth engine, token store, provider clients, callback activity |
| `core/memory/` | SQLCipher memory store, encrypted preferences, local entitlement system |

## Tech

- Kotlin 2.2.x, Jetpack Compose (Material 3)
- Android Gradle Plugin 8.11.x, Gradle 8.13 (wrapper included)
- Room 2.7.x (KSP), SQLCipher 4.6.x, OkHttp 4.12.x, Custom Tabs
- `minSdk 26`, `targetSdk` / `compileSdk 36`
- JVM target 17
- Application/package ID: `ai.shadowcore`

## Build

```bash
./gradlew assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/`.

### Debug keystore

A dedicated debug keystore is committed at `keystore/debug.keystore`
(store/key password `android`, alias `shadowcore-debug`) so that every machine and CI
produce debug APKs with the same signature. It is a **debug-only** key — never reuse it
for release builds.

## CI

`.github/workflows/build.yml` builds a debug APK on every push (and on manual
`workflow_dispatch` runs) and uploads it as a workflow artifact named
`shadow-core-debug-apk`.

## Permissions you grant explicitly

- **Microphone** — wake-phrase spotting and live sessions (foreground service with
  microphone type).
- **Display over other apps** — for the optional floating orb.
- **Accessibility** — screen reading and generic actions, with an exact description of
  every capability shown before you enable it.
- **Notification listener** — reading notifications and replying through apps' own
  reply actions.
- **Termux RUN_COMMAND** — launching the CLIs you installed, only from the Builder
  screen.

## Clean-room statement

This repository is an original work. It was inspired by the *ideas* behind
voice-assistant products and on-device coding agents, but it contains **no code,
assets, strings or UI design from any commercial or third-party app**. Everything here
was created from scratch for Shadow Core.
