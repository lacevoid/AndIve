# Architecture

## Provenance

andIve is a raw, direct Android port of [DeskDive](https://github.com/lymvista/DeskDive) by lymvista, built using Google AI Studio. Upstream DeskDive is a Rust desktop screen-use agent for Linux, Windows, and macOS (MIT OR Apache-2.0). This repository keeps the upstream concept structure (agent loop, model profiles, MCP surface, safety gate) and maps it onto Android platform primitives: an AccessibilityService gesture bridge instead of desktop input injection, and Firebase AI Logic (Gemini, server-side, App Check guarded) instead of a local model runtime.

## Module map

Single Gradle module (`:app`), package `com.example`, application id `com.aistudio.deskdive.qvnxkp`.

| Area | Location | Responsibility |
| --- | --- | --- |
| Entry point | `MainActivity.kt` | Launches the Compose navigation host. |
| Screens | `ui/screens/` | `AgentScreen`, `ModelsScreen` (BYOM profiles), `McpScreen` (MCP diagnostics), `SafetyScreen` (confirm gate and emergency stop settings). |
| View model | `viewmodel/DeskDiveViewModel.kt` | UI state holder between screens and data/AI layers. |
| Accessibility bridge | `accessibility/DeskDiveAccessibilityService.kt` | Executes user-approved tap, swipe, and navigation gestures locally. Declared in `AndroidManifest.xml` with `accessibility_service_config.xml`. |
| AI layer | `data/ai/` | `DeskDiveAgentEngine` (agent reasoning loop) and `AppCheckHelper` (Firebase App Check for server-side Gemini calls). |
| Local data | `data/local/` | Room database (`DeskDiveDatabase`, `DeskDiveDao`), `DeskDiveRepository`, and `SafetyPreferencesRepository` backed by DataStore. |
| Models | `data/model/DeskDiveModels.kt` | Domain models shared across layers. |
| UI kit | `ui/components/HudComponents.kt`, `ui/theme/` | Shared HUD components and Material 3 theme (color, typography). |

## Data flow

1. The user interacts with the Agent, Models, MCP, and Safety screens.
2. `DeskDiveViewModel` coordinates state and calls the repository and AI layers.
3. The agent engine produces proposed actions; safety preferences and the local Confirm Gate decide whether an action may proceed.
4. Approved gestures are executed on-device by `DeskDiveAccessibilityService`. Nothing in the gesture bridge bypasses the confirm gate: the service description states gestures run locally only after passing the Confirm Gate and physical takeover guardrails.
5. Agent state persists in Room; safety preferences persist in DataStore.

## Platform facts

- Min SDK 24, target SDK 36, compile SDK 36 (minor API level 1).
- Permissions declared in the manifest: `INTERNET` and `ACCESS_NETWORK_STATE`.
- Cleartext traffic is enabled in the manifest (`android:usesCleartextTraffic="true"`); review this before production distribution.
- No client-side Gemini API key: inference is server-side through Firebase AI Logic with App Check (see `.env.example`).
