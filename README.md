# Shadow Core

**Shadow Core** is an original, clean-room Android project: a Kotlin + Jetpack Compose
scaffold for a voice-driven personal assistant with an on-device coding agent at its
centre.

It is *inspired by* the general **concepts** of voice assistants and on-device coding
agents — nothing more. This is a ground-up build: **no code, assets, strings, icons or
UI design have been copied from, or shared with, any existing or commercial
application.** Every source file, resource and piece of artwork in this repository was
written specifically for Shadow Core.

## Modules

| Module | Purpose |
| --- | --- |
| `app/` | Compose application shell (single-activity UI, entry point) |
| `core/voice/` | Voice pipeline contracts: speech capture in, synthesis out |
| `core/automation/` | Turning user intents into safe, user-visible on-device actions |
| `core/agent/` | On-device agent runtime: tasks, tools and the execution loop |
| `core/connectors/` | Registry and contracts for external service connectors |
| `core/memory/` | Long-term memory contracts plus a first in-memory store (with unit tests) |

## Tech

- Kotlin 2.2.x, Jetpack Compose (Material 3)
- Android Gradle Plugin 8.11.x, Gradle 8.13 (wrapper included)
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

## Clean-room statement

This repository is an original work. It was inspired by the *ideas* behind
voice-assistant products and on-device coding agents, but it contains **no code,
assets, strings or UI design from any commercial or third-party app**. Everything here
was created from scratch for Shadow Core.
