# AeroFlow Phase 3 Architecture

AeroFlow Phase 3 expands from single-mode hand tracking into an offline, multi-modal gesture control system supporting **Hand**, **Head Pose**, **Face / Eye Blendshapes**, **Pose Lite**, and **Fusion** modes while keeping memory, CPU, and thermal load bounded on mid-range devices (baseline target: **MediaTek Helio G85, 4 GB RAM, Android 13**).

---

## 1. High-Level Multi-Modal Pipeline

```mermaid
flowchart LR
    Cam["Single CameraX Stream<br/>(Preview + ImageAnalysis)"] --> Router["TrackerRouter<br/>(Mode + Thermal/FPS Guard)"]
    Cam -.->|dynamic attach/detach| Surfaces["Preview Surfaces<br/>(Card / Fullscreen / Mini-Monitor / PiP)"]

    Router --> Hand["HandLandmarker<br/>hand_landmarker.task"]
    Router --> Face["FaceLandmarker<br/>face_landmarker.task"]
    Router --> Pose["PoseLandmarker Lite<br/>pose_landmarker_lite.task"]

    Hand --> Frame["TrackingFrame"]
    Face --> Frame
    Pose --> Frame

    Frame --> Catcher["Unified Movement Catcher<br/>(Filter → Velocity → Calibration →<br/>Clutch → Hysteresis → Cooldown)"]
    Catcher --> Actions["AccessibilityService / Overlay /<br/>Quick Settings Tile"]
```

---

## 2. Multi-Modal `TrackerRouter`

`TrackerRouter` coordinates which MediaPipe task(s) receive each incoming frame based on the active `TrackingMode`:

| Mode | Active Task(s) | Primary Cadence | Secondary Cadence | Notes |
| --- | --- | --- | --- | --- |
| `HAND` | `HandLandmarker` | Every frame (1×) | — | Default mode; lowest conflict with face occlusion |
| `HEAD` | `FaceLandmarker` (transformation matrix / landmarks) | Every frame (1×) | — | Yaw / pitch / roll relative to neutral pose |
| `FACE_EXPRESSION` | `FaceLandmarker` (with blendshapes enabled) | Every frame (1×) | — | Blink, double-blink, wink, brow raise, jaw/smile holds |
| `POSE` | `PoseLandmarker Lite` | Every frame (1×) | — | Upper-body arm raise, lean, shrug, presence/absence |
| `FUSION` | `HandLandmarker` (primary) + `FaceLandmarker` (secondary) | Every frame (1×) | Every `secondaryCadenceDivisor` frame (default 2×–3×, adaptive) | Avoids running both heavy networks simultaneously on every frame |

### Thermal & FPS Guard
- Monitors `ThermalGuardState` (`NORMAL`, `WARM`, `THROTTLED`, `LOW_BATTERY`), rolling inference latency (`p50`/`p95`), and battery percentage.
- When transitioning `NORMAL → WARM → THROTTLED`, the guard automatically:
  1. Raises `secondaryCadenceDivisor` in `FUSION` mode (e.g., `2 → 3 → 4`).
  2. Lowers target analysis frame rate.
  3. Optionally downgrades blendshape/overlay HUD updates before pausing tracking cleanly if `LOW_BATTERY` threshold is reached.

---

## 3. Single Shared CameraX Stream Architecture

Android cameras do not allow two independent processes or lifecycles in the same app to open the front camera simultaneously without revocation. AeroFlow therefore binds **exactly one** CameraX session on a single `LifecycleOwner`:

- **Use cases bound once:**
  1. `ImageAnalysis` — feeds low-resolution `STRATEGY_KEEP_ONLY_LATEST` frames into `TrackerRouter` (always active while tracking runs).
  2. `Preview` — remains bound with a dynamically swapped `Preview.SurfaceProvider`.
- **Dynamic attach / detach surfaces (zero camera reopen):**
  - **Embedded Preview Card** (Dashboard)
  - **Fullscreen Live Monitor** (with toggleable `FIT`/`FILL`, mirror, skeleton/mesh, head gizmo, trails, FPS HUD layers)
  - **Floating Mini-Monitor** (`SYSTEM_ALERT_WINDOW` draggable/resizable overlay with adjustable opacity)
  - **Native Picture-in-Picture (PiP)** (`enterPictureInPictureMode` on API 26+, optional auto-enter when leaving the Activity)
- Switching between any of these views simply swaps or detaches the `SurfaceProvider` without unbinding CameraX or interrupting `ImageAnalysis` inference.

---

## 4. Unified Movement Catcher Pipeline

Every modality emits into a common `TrackingFrame` container processed by one deterministic pipeline:

```text
TrackingFrame
  → AdaptiveOneEuroFilter (speed-adaptive smoothing for landmarks, angles, blendshapes)
  → VelocityAndAccelerationEstimator (Δx/Δt, Δ²x/Δt², angular velocity for flicks/nods)
  → RelativeNeutralCalibration (captures user's resting yaw/pitch/roll & hand scale)
  → IntentClutchGate (optional PALM_FACING / GAZE_FORWARD / EYEBROW_HOLD gate)
  → HysteresisStateMachine (IDLE → ARMED → TRIGGERED → COOLDOWN)
  → TemporalConfirmation (consecutive-frame / hold-duration verification)
  → ContextAwareCooldowns (per-gesture refractory period, e.g., blinkMinRefractoryMs = 220 ms)
```

Design goals:
- **Zero false bursts:** `blinkMinRefractoryMs` and per-gesture cooldowns suppress double-fires from natural blinks or noisy transitions.
- **Posture drift tolerance:** Relative neutral calibration lets users re-center head pose while lying down, sitting upright, or mounting the phone at an angle.
- **Intent gating:** Optional `IntentClutchMode` prevents casual head turns or background hand movements from triggering actions.

---

## 5. Offline Model Bundle Summary

All three official MediaPipe float16 models are fetched at build time via `scripts/download_models.sh` (never committed to Git) and bundled uncompressed (`noCompress += "task"`):

| Asset | Official Size | MiB | Role |
| --- | ---: | ---: | --- |
| `hand_landmarker.task` | `7,819,105` B | ~7.46 MiB | 21 3D hand landmarks |
| `face_landmarker.task` | `3,758,596` B | ~3.58 MiB | Face mesh, head pose, optional blendshapes |
| `pose_landmarker_lite.task` | `5,777,746` B | ~5.51 MiB | 33 upper/full-body pose landmarks (lite) |
| **Total** | **`17,355,447` B** | **~16.55 MiB** | **100% offline inference** |

---

## 6. Target Frame Budget — Helio G85 / 4 GB RAM / Android 13

These are **engineering design targets** (not benchmark claims); actual throughput depends on ambient temperature, OEM throttling, lighting, and whether `Delegate.GPU` initializes cleanly on Mali-G52 MC2:

| Tracking Mode | Target Analysis FPS | Primary Frame Budget | Secondary Cadence | Expected Thermal Profile |
| --- | ---: | ---: | --- | --- |
| `HAND` | 15–24 fps | ~35–55 ms | — | Moderate (sustainable with idle throttle) |
| `HEAD` | 18–25 fps | ~30–45 ms | — | Low–Moderate |
| `FACE_EXPRESSION` | 15–22 fps | ~38–58 ms | — | Moderate (blendshapes add overhead) |
| `POSE` (Lite) | 12–18 fps | ~45–70 ms | — | Moderate |
| `FUSION` (`HAND` + `HEAD`/`FACE`) | 10–15 fps (primary) | ~55–85 ms | 1 in 2–4 frames | High (Thermal Guard actively throttles) |

### Memory Budget Guidelines (4 GB RAM Device)
- Load only the MediaPipe task(s) required by the active `TrackingMode`; close unused landmarkers when switching modes.
- Keep `ImageAnalysis` resolution low (`256×192` to `320×240`) with `STRATEGY_KEEP_ONLY_LATEST` to prevent frame queuing and GC spikes.
- Reuse landmark/feature `FloatArray` buffers inside filters and matchers to avoid per-frame allocations.
