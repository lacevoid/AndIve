# andIve

[![Release APK](https://github.com/lacevoid/andIve/actions/workflows/release-apk.yml/badge.svg)](https://github.com/lacevoid/andIve/actions/workflows/release-apk.yml)

andIve (DeskDive Android port): multimodal AI screen-use agent with local confirm gate, emergency stop, BYOM profiles, and Accessibility/MCP diagnostics.

andIve is an Android application built with Kotlin and Jetpack Compose. It pairs an accessibility gesture bridge with on-device safety controls: the accessibility service executes only user-approved tap, swipe, and navigation gestures after they pass the local Confirm Gate and physical takeover guardrails. AI inference runs server-side through Firebase AI Logic (Gemini) guarded by App Check, so no client-side Gemini API key is required.

## Provenance

andIve is a raw, direct Android port of [DeskDive](https://github.com/lymvista/DeskDive) by lymvista, built using Google AI Studio. The upstream DeskDive is a Rust desktop screen-use agent for Linux, Windows, and macOS; this repository carries that concept to Android as-is, in Kotlin and Jetpack Compose, rather than as a redesign. Upstream DeskDive is licensed MIT OR Apache-2.0. This repository has no license file yet; add the upstream license text and attribution before distributing builds.

## Features

- **Agent screen**: the main screen-use agent surface.
- **Models screen**: bring-your-own-model (BYOM) profiles.
- **MCP screen**: diagnostics for the Model Context Protocol integration.
- **Safety screen**: confirm gate, emergency stop, and takeover guardrails.
- **Local gesture bridge**: `DeskDiveAccessibilityService` performs tap, swipe, and navigation gestures locally, only after user approval.
- **Local persistence**: Room database for agent state, DataStore preferences for safety settings.

## Project structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # App entry point and navigation host
├── accessibility/                   # Accessibility gesture bridge service
├── data/
│   ├── ai/                          # Agent engine and App Check helper
│   ├── local/                       # Room database, DAO, repositories
│   └── model/                       # Domain models
├── ui/
│   ├── components/                  # Shared HUD components
│   ├── screens/                     # Agent, Models, MCP, Safety screens
│   └── theme/                       # Material 3 theme, color, typography
└── viewmodel/                       # DeskDiveViewModel
```

See [docs/architecture.md](docs/architecture.md) for the module map.

## Requirements

- JDK 17
- Android SDK with platform 36 and build-tools 36.0.0
- Gradle wrapper is included; no separate Gradle install is needed.

## Build

```sh
./gradlew :app:assembleDebug   # debug APK (installable, debug-signed)
./gradlew :app:installDebug    # build and install on a connected device/emulator
./gradlew :app:testDebugUnitTest
```

Release builds use the release signing config in `app/build.gradle.kts`, which reads the keystore from the `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` environment variables. See [docs/development.md](docs/development.md) for details.

## Releases and APK downloads

Every published GitHub Release gets an installable APK attached automatically by the [Release APK workflow](.github/workflows/release-apk.yml): a release-signed APK when signing secrets are configured in the repository, otherwise a debug-signed APK. See [docs/releases.md](docs/releases.md) for the release procedure and keystore secret setup.

## Documentation

- [Architecture](docs/architecture.md): module map and data flow.
- [Development](docs/development.md): prerequisites, build, test, and configuration.
- [Releases](docs/releases.md): how release APKs are produced and attached.

## Stack

Kotlin 2.4, Jetpack Compose (Material 3), Room, DataStore, Navigation Compose, OkHttp, Firebase AI Logic with App Check. Minimum Android API 24, target Android API 36.
