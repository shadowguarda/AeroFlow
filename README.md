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

## Phase 2 Upgrades (`v1.1.0-dev`)

- **Dynamic App Icon Switcher:** 4 `<activity-alias>` icons generated offline with Python `Pillow 13.0.0` (`scripts/generate_icons.py`):
  - **Cosmic Black Hole** *(default)* — pixel-art eclipse/black-hole centered inside the 66dp/108dp adaptive safe zone on pure `#000000`.
  - **AMOLED Dark**, **Neon Glass**, and **Minimal Mono** built-in variants with Android 13+ monochrome themed icons.
  - Note: Some OEM launchers take 2–10 seconds (or returning to the home screen) to refresh the icon after switching.
- **Vision & Latency:** Safe `Delegate.GPU` probe with automatic `Delegate.CPU` fallback (on init errors or sustained `> 120ms` EMA), circular-buffer `p50`/`p95` inference latency metrics, and low-light detection with gentle CameraX exposure compensation.
- **Signal Processing & Custom Studio:** Adaptive per-landmark 3D `OneEuroFilter` (21 reusable filters/hand), hysteresis enter/exit gating (`IDLE`/`ARMED`/`TRIGGERED`/`COOLDOWN`), motion-energy gate, variance-weighted static template matching, and velocity-fused, path-length-normalized Sakoe-Chiba DTW with idle-frame motion trimming.
- **Air Mouse & Overlay:** 150ms anti-jitter pinch cursor X/Y freeze window, sticky dead zone, velocity acceleration curve, `CursorStyle.NEON`, sleek AMOLED Liquid Glass floating panel, and toggleable `HapticFeedbackHelper` ticks.
- **Flagship UI:** AMOLED `#000000` Liquid Glass cards (zero heavy `RenderEffect` blur), pulsing hero status ring, fingertip velocity trail & pinch-distance arc on `LiveSkeletonCanvas`, real installed app icons in Profiles, and `App Icon` / `Haptics` controls in Settings.

## Phase 3 Upgrades (`v1.2.0-dev`)

- **Multi-Modal Tracking (`TrackerRouter`):** Switch between **Hand** (`H`), **Head** (`Hd`), **Face & Eye** (`F`), **Pose Lite** (`P`), and **Fusion** (`H+Hd` — Hand every frame + cadenced Head/Face every `2`/`3`/`4` frames).
- **Live Monitor & PiP:** Single shared CameraX preview stream supporting an **Embedded Monitor Card** on Home, a YouTube-style **Fullscreen Monitor** (portrait & landscape, auto-hide HUD, `Fit`/`Fill`, `Mirror`, layer chips), a **Floating Mini-Monitor** overlay (3 snap sizes, opacity, magnetic edge snap, privacy dot), and **Native Picture-in-Picture** with auto-enter.
- **Unified Movement Catcher:** Adaptive `OneEuroFilter`, relative neutral head calibration ("Center Head"), intent clutch gate, refractory blink guard (`220ms`), temporal confirmation window, context-aware cooldowns, and Custom Studio Signal Quality Meter.
- **Quick Settings Tile & Hands-Free Presets:** Control AeroFlow from the notification shade via `AeroFlowTileService`, and apply one-tap profiles for **Cooking/Eating**, **Reading**, and **Workout**.
- **Thermal & Battery Guard:** Steps down secondary fusion cadence or warns automatically under thermal pressure or low battery.

## MediaPipe Model Setup

AeroFlow bundles all 3 official MediaPipe float16 models (~16.55 MiB total) in `app/src/main/assets/` (`hand_landmarker.task`, `face_landmarker.task`, `pose_landmarker_lite.task`). To download or refresh them:

```bash
chmod +x scripts/download_models.sh
./scripts/download_models.sh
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
- **Notification Access** (`BIND_NOTIFICATION_LISTENER_SERVICE`): Optional, enables accurate Media Session metadata & ±5/10/15/30 s seek (falls back to standard `KeyEvent` media buttons if not granted).

## Phase 4 Highlights
- **Direct `qpst4/XGesture` Adaptation (AGPL-3.0):** Concentric 8-slice Ring Launcher, spring-damped Pro Air Cursor (6 skins including **Classic Mouse Arrow** & **Custom Cursor** with live interactive preview pad, color picker, size/opacity/speed/sensitivity sliders, glow/trail/click-animation toggles), and draggable Quick Tools frosted-glass panel.
- **Enhanced Multi-Modal Tracking Lines:** Live skeleton bone lines for Hand & Pose, posture centerline, Head dead-zone reticle & directional vector lines, Face blendshape meters, and emerald `GOT IT` lock confirmation pill.
- **Media Automation & OEM Survival:** `AeroFlowMediaListenerService` + `MediaSessionController` seek fallback and `VendorBatterySurvival` one-tap battery/autostart intents (Realme/Oppo/ColorOS, Xiaomi/HyperOS, Vivo, OnePlus, Samsung, Stock).
- **Sleep Guard & 3s Replay Debugger:** Eye-closure & away auto-pause FSM with one-tap Resume, plus RAM-only normalized landmark replay buffer (zero video/photos saved).
- **AMOLED Liquid Glass UI:** Pure `#000000` base, subtle top-edge glass borders, `#8B5CF6` & `#38BDF8` accents, `NowPlayingMiniBar`, `CursorSkinPicker`, optional GPU blur (OFF by default).

## Documentation

- [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) — Attribution for adapted `qpst4/XGesture` files & dependencies
- [docs/RESEARCH.md](docs/RESEARCH.md) — Reference repository analysis and MediaPipe patterns
- [docs/LIMITATIONS.md](docs/LIMITATIONS.md) — Honest Android OS and hardware limitations
- [docs/SIGNING.md](docs/SIGNING.md) — Release signing and GitHub Secrets guide
- [CONTRIBUTING.md](CONTRIBUTING.md) — Contribution guidelines and PR checklist
- [CHANGELOG.md](CHANGELOG.md) — Version history

## License

Licensed under the [GNU Affero General Public License v3.0 (AGPL-3.0)](LICENSE). See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for adapted third-party components.
