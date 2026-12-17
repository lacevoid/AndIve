# Development

## Prerequisites

- JDK 17 (required by Android Gradle Plugin 9.x)
- Android SDK platform 36 and build-tools 36.0.0 (`sdkmanager --install "platforms;android-36" "build-tools;36.0.0"`)
- The Gradle wrapper downloads Gradle 9.3.1 on first use; no separate Gradle install is needed.

## Build and test

```sh
./gradlew :app:assembleDebug        # debug APK at app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:installDebug         # build and install on a connected device or emulator
./gradlew :app:testDebugUnitTest    # JVM unit tests (JUnit + Robolectric)
./gradlew :app:connectedAndroidTest # instrumented tests; needs a device or emulator
```

## Configuration

- Copy `.env.example` to `.env` only if you add client configuration variables. No client-side Gemini API key is required: Gemini inference runs server-side through Firebase AI Logic guarded by App Check, exactly as `.env.example` states.
- `google-services.json` is optional for local builds. The google-services Gradle plugin is configured with `MissingGoogleServicesStrategy.WARN`, so a missing file warns instead of failing the build. Firebase-backed features need a real `google-services.json` at runtime.
- The Secrets Gradle Plugin reads `.env` (falling back to `.env.example`) and exposes values to the app; `FIREBASE_APPCHECK_DEBUG_TOKEN` is on its ignore list.

## Signing

Two signing configs exist in `app/build.gradle.kts` (do not remove them; they are required by the Google AI Studio project format this port was built with):

- `debugConfig` (build type `debug`): keystore at repository root `debug.keystore`, alias `androiddebugkey`, passwords `android`. Generate it once locally if missing:

  ```sh
  keytool -genkeypair -v -keystore debug.keystore -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android -dname "CN=Android Debug,O=Android,C=US"
  ```

  `debug.keystore` is gitignored. CI generates this keystore on the fly for debug builds.

- `release` (build type `release`): keystore path from the `KEYSTORE_PATH` environment variable (default `<rootDir>/my-upload-key.jks`), store password from `STORE_PASSWORD`, key password from `KEY_PASSWORD`, alias `upload`. Locally, provide all three via environment or a local (gitignored) keystore file. CI receives them from repository secrets; see [releases.md](releases.md).

## Project rules observed in the source

- Accessibility gestures must stay behind the Confirm Gate and takeover guardrails; do not add a code path that dispatches gestures without user approval.
- Keep the upstream DeskDive concept mapping in [architecture.md](architecture.md) when porting further upstream behavior; this repository is a direct port, not a redesign.
