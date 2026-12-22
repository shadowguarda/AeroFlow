# AeroFlow Research & Reference Analysis

This document records the technical research conducted before finalizing AeroFlow's architecture. All repository metadata, dependency versions, and model URLs were verified directly against GitHub, Google Maven, and Google Cloud Storage on **December 21, 2026**.

## 1. Reference Repository Survey

| Repository | Language | License | Stars / Forks | SDK (`min`/`target`/`compile`) | Vision / ML Stack | Last Updated |
| --- | --- | --- | --- | --- | --- | --- |
| [`7wiligh7/Air-gesture`](https://github.com/7wiligh7/Air-gesture) | Kotlin | MIT | 2 / 0 | 26 / 35 / 35 | CameraX 1.3.1, MediaPipe `tasks-vision:0.10.18` (`hand_landmarker.task`) | 2026-11-10 |
| [`VerFer2521/AirGestures`](https://github.com/VerFer2521/AirGestures) | Kotlin | MIT | 0 / 0 | 24 / 37 / *37+* | CameraX 1.3.4, MediaPipe `tasks-vision:0.10.14` (`gesture_recognizer.task`) | 2026-10-24 |
| [`bareqmaher-arch/Air-Gesture-Mobile`](https://github.com/bareqmaher-arch/Air-Gesture-Mobile) | Kotlin | **None** | 0 / 0 | 26 / 35 / 35 | CameraX 1.3.2, MediaPipe `tasks-vision:0.10.14` (Hand Landmarker) | 2026-05-06 |
| [`Git-Frk/GestureControl`](https://github.com/Git-Frk/GestureControl) | Kotlin | MIT | 1 / 2 | 33 / 35 / 35 | CameraX 1.4.2, MediaPipe `tasks-vision:0.10.21` (`hand_landmarker.task`) | 2026-12-04 |
| [`Serg1o2/GestureControl`](https://github.com/Serg1o2/GestureControl) | Kotlin | MIT | 1 / 0 | 26 / 35 / 35 | CameraX 1.4.1, MediaPipe `tasks-vision:0.10.20`, LiteRT 1.4.2, Compose BOM 2024.12.01, Hilt 2.53.1, Room 2.6.1 | 2026-10-24 |
| [`ayxse/MotionScroll`](https://github.com/ayxse/MotionScroll) | Kotlin | Apache-2.0 | 29 / 1 | 24 / 34 / 34 | CameraX, ML Kit Face Detection, Compose BOM 2023.10.01 | 2026-11-24 |

> **License note:** `bareqmaher-arch/Air-Gesture-Mobile` has **no license file** (`NONE`). AeroFlow does not copy or derive code from it. The initial surveyed repos use MIT or Apache-2.0 (`Serg1o2/GestureControl` additionally licenses its trained models separately under CC BY-SA 4.0 / CC BY 4.0 in `LICENSE-MODELS.md`). In Phase 4, AeroFlow adapted code and patterns from [`qpst4/XGesture`](https://github.com/qpst4/XGesture) (**AGPL-3.0**), so AeroFlow transitioned from Apache-2.0 (Phases 1–3) to **AGPL-3.0** (`LICENSE`). See [`THIRD_PARTY_NOTICES.md`](../THIRD_PARTY_NOTICES.md).

### Per-Repository Architecture Notes

#### 1. `7wiligh7/Air-gesture` (MIT)
- **Architecture:** Low-resolution front camera analysis stream (`256×192`, no preview required) → MediaPipe Hand Landmarker (21 keypoints) → `HandGestureDetector` (pose classification + wave & cursor state machines) → `AirGestureService` (`AccessibilityService`) → `GestureExecutor` (`GestureDescription` dispatch).
- **Notable patterns:**
  - `FakeLifecycleOwner` to bind CameraX cleanly inside a background service.
  - Adaptive idle throttling (5 fps when idle, full rate when a hand appears) and screen-off pause.
  - Distance gating via palm span (wrist → middle MCP) to ignore distant passersby (> 70–90 cm).
  - Multi-hand tie-breaking favoring the hand closest to frame center.
  - Dedicated `GameGuard` and `GestureTileService` (Quick Settings toggle) plus lightweight `WaveHintOverlay` pill feedback.
- **Pitfalls:** Relies heavily on hardcoded GPU delegate assumptions; non-Compose XML UI; Chinese-only docs/strings.

#### 2. `VerFer2521/AirGestures` (MIT)
- **Architecture:** Classic View-based Activities (`MainActivity`, `OnboardingActivity`, `GuideActivity`, `SettingsActivity`) + `GestureEngine` + `AirGestureAccessibilityService` + `OverlayService` + `PhoneActions` + `Autopilot` (voice commands).
- **Notable patterns:**
  - Battery saver pauses the camera when the screen turns off.
  - Dedicated visual feedback widgets (`HandSkeletonOverlayView`, `HoldRingView`, `HandStageView`) that show hand skeleton without displaying the user's face.
- **Pitfalls:** Uses `gesture_recognizer.task` instead of raw landmarks (less flexible for custom AeroFlow gestures like pinch-drag and snap/flick state machines), mixes voice/TTS/DeviceAdmin/Autopilot scope, bundles `MyDeviceAdminReceiver` and `targetSdk = 37` with older `tasks-vision:0.10.14`, and lacks modular architecture or unit tests.

#### 3. `bareqmaher-arch/Air-Gesture-Mobile` (No License)
- **Architecture:** Minimal 4-class Kotlin app (`MainActivity`, `FloatingOverlayService`, `GestureAccessibilityService`, `HandDetector`) built solely for 1-finger / 2-finger vertical swipes in short-video apps (Reels/TikTok/Shorts).
- **Notable patterns:** Confirms that a ~0.3s pose-hold progress indicator on a floating toggle reduces accidental swipes.
- **Pitfalls:** No license (do not copy code), hardcodes short-form video swipe gestures only, Groovy Gradle, older dependencies.

#### 4. `Git-Frk/GestureControl` (MIT)
- **Architecture:** Cleanly separated packages under `dev.gestureos`:
  - `camera/CameraSession.kt` and `tracking/HandTracker.kt`
  - `recognition/` (`GestureClassifier`, `GestureStateMachine`, `HandGeometry`, `LandmarkSmoother`, `RecognitionConfig`)
  - `cursor/` (`CursorFilter`, `CursorMapping`, `CursorPoseDetector`, `CursorStateMachine`)
  - `motion/` (`MotionPoseDetector`, `MotionStateMachine`)
  - `accessibility/` (`DispatchGuard`, `DisplayMapping`, `SwipeGeometry`, `SystemCursorEngine`, `SystemCursorOverlay`, `SystemInteractionEngine`)
  - `service/` (`TrackingLifecycle`, `TrackingService`, `TrackingStore`)
- **Notable patterns:**
  - Downloads `hand_landmarker.task` via Gradle from the official GCS URL rather than committing large binaries to Git.
  - Explicit `DispatchGuard` and `DisplayMapping` to handle rotation, mirroring, and gesture cooldowns.
  - Tested on a budget tablet (Nokia T20, 60–90 cm distance) — very relevant for mid/low-end hardware like Helio G85.
  - Foreground service with an explicit **Stop tracking** notification action.
- **Pitfalls:** `minSdk = 33`, which excludes Android 8–12 devices.

#### 5. `Serg1o2/GestureControl` (MIT for code)
- **Architecture:** Most mature modern stack among the surveyed projects. Multi-module Gradle setup (including `:gestures` pure JVM/Kotlin logic tests), Jetpack Compose + Material 3, Hilt, Room, DataStore, CameraX, MediaPipe Hand Landmarker, and a fine-tuned LiteRT pose classifier.
- **Notable patterns:**
  - **`SecureWindowProbe.kt`**: Probes/handles protected windows honestly rather than silently assuming `dispatchGesture` always works.
  - **`ScreenStateMonitor.kt`**: Stops camera immediately on screen-off/lock.
  - **`AccessibilityDisclosureScreen.kt`**: Prominent in-app disclosure before requesting Accessibility permission.
  - **Per-app scoping (`ForegroundAppTracker`)**: Only activates the camera/gestures for user-selected apps.
  - **Deterministic state machine** layered on top of landmark detection for trajectories, holds, and debouncing (plus measured phantom-trigger and low-light evaluations).
  - **Pure Kotlin gesture module unit tests** (`./gradlew :gestures:test`) — enables CI verification without an emulator.
  - Downloads `hand_landmarker.task` at build time rather than storing the binary in Git.
- **Pitfalls:** Adds Python/TensorFlow ML training pipeline complexity and custom LiteRT model licensing; AeroFlow keeps v1 focused on MediaPipe Hand Landmarker + deterministic Kotlin state machines.

#### 6. `ayxse/MotionScroll` (Apache-2.0)
- **Architecture:** Compact Compose + CameraX + ML Kit Face Detection app for hands-free scrolling using head tilt (`CameraService`, `CameraOverlayService`, `ScrollAccessibilityService`).
- **Notable patterns:**
  - Three explicit scroll modes: **Continuous**, **Skip** (fixed distance + cooldown), and **Delay** (fixed distance + configurable cooldown).
  - Emphasizes the critical UX requirement of a **quick-toggle overlay shortcut** so users can disable tracking immediately before using touch navigation.
- **Pitfalls:** Uses ML Kit face detection (head tilt only, no hand gestures), older `compileSdk = 34` / Compose BOM `2023.10.01`, default template package `com.example.cameraapp`.

---

## 2. Official MediaPipe Tasks Vision Reference

Verified sources:
- Android Setup Guide: `https://developers.google.com/edge/mediapipe/solutions/setup_android`
- Hand Landmarker Guide: `https://developers.google.com/edge/mediapipe/solutions/vision/hand_landmarker`
- Official Android Sample (`HandLandmarkerHelper.kt`): `https://github.com/google-ai-edge/mediapipe-samples/tree/main/examples/hand_landmarker/android`

### Verified Artifact & Model Coordinates

> **Important:** `com.google.mediapipe:tasks-vision` is published on **Google Maven (`google()` / `https://dl.google.com/dl/android/maven2/`)**, **not** Maven Central (`repo1.maven.org` returns HTTP 404).

- **Latest verified release on Google Maven:** `com.google.mediapipe:tasks-vision:1.5.0`
  - Metadata `lastUpdated`: `20261218165529` (December 18, 2026)
  - POM check (`tasks-vision-1.5.0.pom`): `HTTP/2 200`
  - Note: `1.4.0` is also published (`HTTP/2 200`).
  - Older surveyed repos pinned `0.10.14`–`0.10.21` (2024–2025).
  - Note: Google's Android setup guide documents `minSdk = 28` for MediaPipe Tasks as of late 2026.
- **Official Hand Landmarker model URL:**
  - `https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task`
  - Verified: `HTTP/2 200`, `7,819,105` bytes (~7.46 MiB), `last-modified: Wed, 26 Apr 2023 03:33:24 GMT`, MD5 (base64): `FTGEMOo4UWcP6ZFBFqnPrQ==`, CRC32C: `jJyZRw==`.

### Official `HandLandmarkerHelper` Patterns to Adopt
- Use `RunningMode.LIVE_STREAM` with `setResultListener` and `setErrorListener` for non-blocking camera streams.
- Reuse a single `HandLandmarker` instance per active session; always `close()` on service teardown to avoid native memory leaks.
- Run inference on a dedicated background executor / single-threaded dispatcher (never the main thread).
- Support graceful fallback from `Delegate.GPU` to `Delegate.CPU` when GPU initialization fails (common on emulators and certain mid/low-end GPUs).
- Remember to pass strictly monotonically increasing `timestampMs` values to `detectAsync(...)`.

---

## 3. Summary: What AeroFlow Adopts vs Avoids

### Adopt
- **Modular Kotlin architecture** with a pure Kotlin gesture/state-machine module testable on the JVM (inspired by `Serg1o2/GestureControl` and `Git-Frk/GestureControl`).
- **MediaPipe Hand Landmarker (`hand_landmarker.task`)** in `LIVE_STREAM` mode with 21 3D landmarks, CPU/GPU delegate fallback, and monotonically increasing timestamps.
- **Low-resolution analysis stream** + **adaptive idle throttling** + **screen-off pause** + **palm-span distance gating** (inspired by `7wiligh7/Air-gesture` and `Serg1o2/GestureControl`).
- **Deterministic state machines** with hold-progress feedback, One-Euro / EMA landmark smoothing, cooldowns, and `DispatchGuard` (inspired by `Git-Frk/GestureControl`, `Serg1o2/GestureControl`, and `ayxse/MotionScroll`).
- **Foreground service** with `camera` foreground service type, persistent **Pause / Stop** notification controls, and a **Quick Settings Tile**.
- **Prominent Accessibility disclosure** and **floating quick-toggle pill** (inspired by `Serg1o2/GestureControl` and `ayxse/MotionScroll`).
- **Build-time model download** (or user-provided asset fetch) with checksum verification instead of committing large binary blobs to Git.

### Avoid
- Copying code from unlicensed repositories (`bareqmaher-arch/Air-Gesture-Mobile`).
- Committing `.task` model binaries or release keystores to Git history.
- Bundling unrelated scope such as voice autopilot, DeviceAdmin receivers, or custom TensorFlow training pipelines in v1.
- Assuming `Delegate.GPU` works on every device/emulator without a CPU fallback.
- Requiring `minSdk 33` unnecessarily or ignoring Android 12–15 background camera and accessibility sideloading rules.
- Hiding Android OS limitations (e.g., `FLAG_SECURE`, DRM, restricted settings).

---

## 4. Phase 2 Upgrades & References

Re-verified on **December 21, 2026**: `com.google.mediapipe:tasks-vision:1.5.0` remains the latest stable release on Google Maven (`dl.google.com/dl/android/maven2`, `lastUpdated: 20261218165529`).

- **Adaptive One-Euro Filter (Casiez, Roussel, Vogel, CHI 2012):**
  - Low-jitter, low-latency speed-adaptive smoothing for 3D hand landmarks. Low cutoff frequency stabilizes stationary poses and cursor holds, while the velocity-proportional `beta` term raises cutoff automatically during fast flicks and air-mouse sweeps to prevent lag.
- **MediaPipe `HandLandmarker` (`com.google.mediapipe:tasks-vision:1.5.0`, Apache-2.0) — GPU Probe & CPU Fallback:**
  - Probes `Delegate.GPU` initialization during startup and falls back automatically to `Delegate.CPU` on failure or unstable drivers. This protects mid/low-end SoCs such as the **MediaTek Helio G85 (Mali-G52 MC2)** and Android emulators from startup crashes or thermal/driver regressions.
- **Anti-Jitter Pinch Cursor Freeze Window & Hysteresis Gating:**
  - **120–180 ms pinch X/Y freeze window:** Locks cursor coordinates briefly when thumb-index pinch onset is detected, preventing the involuntary downward/lateral twitch of the index fingertip from pulling the cursor off a small button before tap dispatch.
  - **Hysteresis enter/exit gating (`IDLE → ARMED → TRIGGERED → COOLDOWN`):** Uses separate tighter enter and looser exit thresholds (e.g., pinch distance ratio) combined with a **motion-energy gate** to suppress boundary chatter and accidental phantom triggers.
- **Custom Gesture Matching Upgrades:**
  - **Variance-weighted template distance + margin ratio:** Static pose matching weights dimensions by inverse sample variance across user recordings and requires a separation margin over the runner-up pose to reject ambiguous hands.
  - **Sakoe-Chiba banded DTW (Sakoe & Chiba, 1978):** Dynamic gesture matching applies path-length normalization and fuses positional landmarks with velocity features inside a constrained warping band to reduce GC pressure, block degenerate alignments, and improve discrimination between slow/fast motions.
- **Dynamic Launcher Icon Switching & Adaptive Monochrome Icons:**
  - Uses Android **`<activity-alias>`** entries switched via `PackageManager.setComponentEnabledSetting(..., PackageManager.DONT_KILL_APP)` so users can pick between `DEFAULT`, `AMOLED_DARK`, `NEON_GLASS`, and `MINIMAL_MONO` without restarting the app process.
  - Follows the Android **108dp adaptive icon canvas / 66dp inner safe zone** and **Android 13+ monochrome themed icon** specification (`ic_launcher_monochrome.png`).
  - **Asset generation tool:** Python **`Pillow 13.0.0`** (verified installed in the build environment).

---

## 5. Phase 3 Multi-Modal Tasks & Android System References

All three official Google MediaPipe float16 `.task` bundles were re-verified via `curl -sI` on **December 21, 2026** (all `HTTP/2 200`, Apache-2.0 licensed under MediaPipe Models):

| Model Asset | Verified Official URL | Exact Size (Bytes) | MD5 (Base64) | CRC32C | Last Modified |
| --- | --- | ---: | --- | --- | --- |
| `hand_landmarker.task` | `https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task` | `7,819,105` (~7.46 MiB) | `FTGEMOo4UWcP6ZFBFqnPrQ==` | `jJyZRw==` | Wed, 26 Apr 2023 03:33:24 GMT |
| `face_landmarker.task` | `https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task` | `3,758,596` (~3.58 MiB) | `sOcnSQehZEQE/vZrKN1thQ==` | `2FSEdQ==` | Wed, 03 May 2023 18:02:21 GMT |
| `pose_landmarker_lite.task` | `https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/1/pose_landmarker_lite.task` | `5,777,746` (~5.51 MiB) | `BKdd33yBGsehpFIyZt19iA==` | `Y2/V6A==` | Thu, 27 Apr 2023 19:45:36 GMT |

Combined offline bundle size: **`17,355,447` bytes (~16.55 MiB)**.

### Additional Official Android API References (Phase 3)
- **MediaPipe Face Landmarker (Android):** `https://developers.google.com/edge/mediapipe/solutions/vision/face_landmarker` — outputs 478 3D face landmarks, optional facial transformation matrix (head pose yaw/pitch/roll), and 52 ARKit-style blendshape coefficients (blink, brow raise, jaw open, smile).
- **MediaPipe Pose Landmarker (Android):** `https://developers.google.com/edge/mediapipe/solutions/vision/pose_landmarker` — outputs 33 3D body landmarks (lite variant selected for CPU/thermal efficiency on Helio G85).
- **Android Picture-in-Picture (PiP):** `https://developer.android.com/develop/ui/views/picture-in-picture` — available on API 26+; requires `android:supportsPictureInPicture="true"` on the hosting Activity and supports `setAutoEnterEnabled(true)` on Android 12+ (API 31+).
- **Android Quick Settings `TileService`:** `https://developer.android.com/develop/ui/views/quicksettings-tiles` — provides one-tap tracking toggle/mode cycling directly from the Quick Settings shade (`BIND_QUICK_SETTINGS_TILE`).

See [`PHASE3_ARCHITECTURE.md`](PHASE3_ARCHITECTURE.md) for the multi-modal `TrackerRouter`, shared CameraX stream, and unified Movement Catcher pipeline design.

---

## 6. Phase 4 Research Notes (`qpst4/XGesture` Adaptation & Glass UI)

Phase 4 inspected 13 Kotlin/Compose files from [`qpst4/XGesture`](https://github.com/qpst4/XGesture) (commit `4a9e8e16bc5a7e2bea10947d7c7f4f8b860acf8d`, **AGPL-3.0**) and adapted only public-API math, physics, overlay rendering, and contrast-safe UI patterns (zero Shizuku/root helpers ported; full attribution in [`THIRD_PARTY_NOTICES.md`](../THIRD_PARTY_NOTICES.md)).

### Key Technical Findings

- **Analytical Spring Physics (`DockSpring.kt`, `OverlayFloatSpringMotion.kt`):**
  - Closed-form critically-damped and underdamped harmonic oscillator integrators remain unconditionally stable across frame-rate drops and jank spikes (`dt >= 0`), unlike explicit Euler integration.
  - Driving analytical springs from Android's `Choreographer.FrameCallback` avoids pulling Compose `AndroidUiDispatcher` / animation dependencies into View-based `:overlay` windows while matching crisp snap feel (`SNAP_STIFFNESS = 3000f`, equivalent `omega ≈ 54.8 rad/s`) plus asymptotic `rubberBandFold` overshoot and a `PointerTapEchoGuard` (200 ms absorption window switched to monotonic `SystemClock.uptimeMillis()`).
- **Concentric Radial Ring Launcher (`FloatingPointerRadialMenu.kt`, `CornerRadialMenuGeometry.kt`, `RingAutoSelectTracker.kt`, `RingLauncherRenderer.kt`):**
  - 8-sector polar hit-testing measured clockwise from 12 o'clock (`atan2(dx, -dy)`) maps directly to AeroFlow's 8 default `RingSliceAction` slices.
  - Outer-to-inner overlap hit-test priority with `1.35f` (`1.55f` in edit mode) hit-slop multipliers and `revealProgress` center interpolation keeps overlapping layers predictable during reveal animations.
  - A one-way squared-distance origin latch (`RingAutoSelectTracker`) compares against the summon origin rather than the clamped edge anchor, preventing edge clamping from shrinking slop tolerance.
  - Two-pass drawing renders the highlighted slot on top (`SELECTION_SCALE = 1.18f`). Unlike the upstream renderer (which allocates `Paint`, `RectF`, `TextPaint`, and `Path` inside draw loops), AeroFlow hoists all draw objects to instance fields for **zero allocations in `onDraw`**.
- **Contrast-Safe Glass Material Luminance Ramp (`MessageGlassMaterial.kt`):**
  - Enforcing a minimum tint alpha floor (`MIN_TINT_ALPHA = 0.55f`) keeps text readable (~4.5:1+ contrast) over translucent surfaces even when local opacity is lowered.
  - Using **fully opaque luminance-ramped text colors** (dark mode: primary `0xFFF7F7FA`, secondary `0xFFE6E6EB`, muted `0xFFC9C9D0`) avoids the muddy appearance of semi-transparent text over glass.
  - Clamping corner radii to `heightPx / 2f` prevents elliptical distortion on compact pills and mini-bars.
- **Optional Blur GPU Cost & 3-Tier Fallback (`MiuixGlassSegmentedTabRow.kt`, `OhoQuickToolsPanel.kt`):**
  - Real-time backdrop blur increases GPU fill-rate and memory bandwidth cost on mid-range SoCs (e.g., Helio G85 / Mali-G52 MC2). Optional blur is therefore **OFF by default**, falling back cleanly to solid/translucent AMOLED dark glass (`0xE62D2D30`-style white-on-dark guarantee, never a light surface behind white icons).
  - Replicating the 3-tier progressive fallback (`scrollable` → `glass` gated on `contentUnderBar` → solid contour) avoids adding the external `miuix` KMP dependency.
- **HWUI Self-Sampling Hazard:**
  - Passing a full-screen backdrop that contains the glass bar itself into a blur sampler creates infinite render-tree recursion and HWUI stack-overflow crashes. Any glass/blur surface must sample strictly from a **bar-excluded content layer**.

