# Contributing to AeroFlow

Thank you for contributing to AeroFlow! AeroFlow is an offline-first, open-source Android Air Gesture Control System licensed under Apache-2.0.

## Code Style & Conventions

- **Language:** Kotlin across all Android/JVM modules, Jetpack Compose (Material 3) for UI.
- **Formatting:** Follow standard Kotlin coding conventions (4-space indentation, explicit return types on public APIs, concise KDoc for public classes/functions).
- **Offline-first privacy rule:** Do **not** add `INTERNET` permission to the app manifest or send camera frames/landmarks off-device.
- **No secrets or large binaries:** Never commit `.jks`, `.keystore`, `keystore.properties`, or large `.task` model binaries.
- **Honest platform handling:** Document OS limitations in `docs/LIMITATIONS.md` rather than hiding failures silently.

## Module Structure

AeroFlow keeps pure gesture/math/state-machine logic separate from Android framework code so core behavior can be unit-tested fast on the JVM without an emulator.

- `:app` — Application entry point, Jetpack Compose UI, Navigation, permissions, and onboarding/disclosure screens.
- Core/gesture modules (as defined in `settings.gradle.kts`) — CameraX capture, MediaPipe Hand Landmarker wrapper, landmark smoothing, deterministic gesture state machines, overlay rendering, `AccessibilityService` execution, and foreground service lifecycle.
- `docs/` — Research notes (`RESEARCH.md`), Android OS constraints (`LIMITATIONS.md`), signing guide (`SIGNING.md`), and user documentation.

## Testing

Before opening a pull request:

1. Run unit tests:
   ```bash
   ./gradlew test
   ```
2. Build the debug APK:
   ```bash
   ./gradlew assembleDebug
   ```
3. Run Android Lint checks if you modified layouts, manifests, or permissions:
   ```bash
   ./gradlew lintDebug
   ```
4. If you changed gesture thresholds, smoothing, or state machines, add deterministic JVM unit tests using synthetic 21-landmark hand sequences.
5. If you changed camera, overlay, or Accessibility behavior, note which physical device(s) and Android API level(s) you tested on in the PR description.

## Pull Request Checklist

- [ ] Changes stay focused on a single feature, bug fix, or docs update.
- [ ] No `INTERNET` permission, telemetry, or cloud SDKs were introduced.
- [ ] No keystores, passwords, or `.task` model binaries are staged in Git.
- [ ] `./gradlew test` and `./gradlew assembleDebug` pass locally.
- [ ] Public APIs and user-facing behavior changes are reflected in `docs/` and `CHANGELOG.md` when appropriate.
- [ ] Contributions are original or compatible with Apache-2.0 (do not copy code from unlicensed repos).
