# AeroFlow

An offline-first, open-source native Android **Air Gesture Control System** built with Kotlin, Jetpack Compose, CameraX, MediaPipe Hand Landmarker, and Android AccessibilityService.

> **100% On-Device Privacy:** AeroFlow processes camera frames strictly in memory on your phone. No cloud APIs, no telemetry, no image recording, and no network uploads.

## Key Features

- **Real-Time Hand Tracking:** CameraX `ImageAnalysis` (`STRATEGY_KEEP_ONLY_LATEST`, single-thread executor, reused `Bitmap` buffers) + Google MediaPipe `tasks-vision:1.5.0` `HandLandmarker` (`float16` model).
- **Built-In Gesture Library:** Static poses (Open Palm, Closed Fist, Thumb Up/Down, Peace, OK, Pinch, Rock, Call Me, etc.), dynamic motions (Swipes, Air Flicks, Wave, Circles, Push/Pull, Hold Still), and experimental advanced gestures (Double Pinch, Pinch & Hold, Air Snap, Two-Hand Zoom).
- **Custom Gesture Studio:** Train personal gestures offline with few-shot samples across 3 modes:
  - `STATIC_POSE` (weighted cosine + Euclidean centroid matching)
  - `DYNAMIC_MOTION` (Sakoe-Chiba banded Dynamic Time Warping)
  - `MULTI_STEP_SEQUENCE` (ordered 2–4 step FSM with timeout)
- **System-Wide Action Execution:** Navigation (Back, Home, Recents, Notifications, Quick Settings, Screenshot API 28+), scrolling (Smart Scroll, smooth/page scroll, Reels/Shorts swipe), touch interaction (Tap, Double Tap, Long Press, Drag, Air Mouse, Pinch Click), and Media/System controls.
- **Per-App Profiles:** Editable starter templates for **Instagram**, **YouTube**, **Browser**, **Gallery**, and **Global Default**, with automatic switching via event-driven `TYPE_WINDOW_STATE_CHANGED` detection.
- **Floating Overlay & Air Mouse:** Non-touchable cursor overlay with dead zone & acceleration curve, plus a lightweight draggable bubble/panel (no expensive GPU blur).
- **AMOLED-First UI:** Jetpack Compose + Material 3 with lightweight translucent cards, Light/Dark/System themes, accent color picker, Live Skeleton Canvas, Diagnostics readout, and a repeatable Calibration Wizard.
- **Backup & Restore:** Strict schema-validated JSON import/export for settings, profiles, and custom gestures, plus one-tap deletion of all custom gesture data.

## Performance Presets

Tuned for budget and mid-range Android devices (e.g., Helio G85 / 4 GB RAM):

| Preset | Resolution | Target FPS | Hands |
| :--- | :---: | :---: | :---: |
| **Battery Saver** | 320×240 | ~10–12 | 1 |
| **Balanced** *(default)* | 480×360 | ~15–20 | 1 |
| **Performance** | 640×480 | ~24–30 | Up to 2 |

## Module Architecture

| Module | Package | Responsibility |
| :--- | :--- | :--- |
| `:core` | `com.aeroflow.core` | Domain models, enums, repository/engine port interfaces, constants |
| `:camera-engine` | `com.aeroflow.camera` | CameraX pipeline, MediaPipe `HandLandmarkerRunner`, throttling, luminance/FPS metrics |
| `:gesture-engine` | `com.aeroflow.gesture` | One-Euro/EMA filters, landmark normalization, built-in classifiers, DTW/FSM custom matcher |
| `:accessibility` | `com.aeroflow.accessibility` | `AeroFlowAccessibilityService`, `AeroFlowActionDispatcher`, `SmartScrollController`, `ActionMappingResolver` |
| `:overlay` | `com.aeroflow.overlay` | `OverlayWindowManager`, `AirMouseController`, `FloatingControlPanelView`, foreground notification |
| `:data` | `com.aeroflow.data` | Room DB, starter profiles, DataStore settings, strict JSON backup manager |
| `:ui` | `com.aeroflow.ui` | AMOLED-first Compose screens, 5-tab navigation, Live Skeleton Canvas, Calibration Wizard |
| `:app` | `com.aeroflow.app` | Manual DI (`AeroFlowContainer`), `GestureControlService`, `MainViewModel`, `MainActivity` |

## MediaPipe Model Setup

AeroFlow bundles the official MediaPipe float16 Hand Landmarker model at `app/src/main/assets/hand_landmarker.task` (~7.5 MiB). To download or refresh it:

```bash
chmod +x scripts/download_hand_landmarker.sh
./scripts/download_hand_landmarker.sh
```

## Build & Test

Requires **JDK 17+** and Android SDK (`compileSdk = 35`, `minSdk = 28` — required by MediaPipe `tasks-vision:1.5.0`).

```bash
# Run unit tests across all modules
./gradlew testDebugUnitTest

# Assemble debug APK
./gradlew :app:assembleDebug
```

For release signing via environment variables or Gradle properties (`KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`), see [docs/SIGNING.md](docs/SIGNING.md).

## Permissions Overview

- **Camera** (`CAMERA`, `FOREGROUND_SERVICE_CAMERA`): Required for on-device hand landmark detection while active.
- **Accessibility Service**: Required to detect the foreground app (for auto-profile switching) and dispatch gestures/global actions.
- **Display over other apps** (`SYSTEM_ALERT_WINDOW`): Optional, enables the Air Mouse cursor and floating control panel.
- **Notifications** (`POST_NOTIFICATIONS`): Required on Android 13+ for the ongoing camera privacy notification.
- **Modify System Settings** (`WRITE_SETTINGS`): Optional, used only for brightness actions.

## Documentation

- [docs/RESEARCH.md](docs/RESEARCH.md) — Reference repository analysis and MediaPipe patterns
- [docs/LIMITATIONS.md](docs/LIMITATIONS.md) — Honest Android OS and hardware limitations
- [docs/SIGNING.md](docs/SIGNING.md) — Release signing and GitHub Secrets guide
- [CONTRIBUTING.md](CONTRIBUTING.md) — Contribution guidelines and PR checklist
- [CHANGELOG.md](CHANGELOG.md) — Version history

## License

Licensed under the [Apache License 2.0](LICENSE).
