# Third-Party Notices

AeroFlow is licensed under the **GNU Affero General Public License v3.0 (AGPL-3.0)** (see [`LICENSE`](LICENSE)). Starting with Phase 4, AeroFlow adopted **AGPL-3.0** to comply with the copyleft licensing requirements of [`qpst4/XGesture`](https://github.com/qpst4/XGesture), from which AeroFlow adapts and references specific Kotlin/Compose algorithms and UI patterns.

> **Historical note:** Earlier releases (Phases 1–3) were distributed under Apache-2.0. Phase 4 transitions the repository license to **AGPL-3.0** in full compliance with `qpst4/XGesture`.

---

## 1. `qpst4/XGesture` (AGPL-3.0)

- **Project:** XGesture (`com.slideindex.app`)
- **Copyright:** Copyright © `qpst4` and XGesture contributors
- **Repository:** `https://github.com/qpst4/XGesture`
- **Commit Inspected:** `4a9e8e16bc5a7e2bea10947d7c7f4f8b860acf8d` (`2026-12-22`)
- **License:** GNU Affero General Public License v3.0 (**AGPL-3.0**)
- **Scope:** Zero Shizuku, root, mobile-data, or task-manager features were ported. Only pure-Kotlin math, state-machine patterns, overlay rendering techniques, and glass-material contrast logic listed below were adapted or referenced.

### Adapted / Referenced Files (13)

| # | Upstream File (`qpst4/XGesture`) | AeroFlow Target Component | Notes on Adaptation |
| ---: | --- | --- | --- |
| 1 | `feature/overlay-panels/src/main/java/com/slideindex/app/overlay/corner/CornerRadialMenuGeometry.kt` | `RingLauncherGeometry` (`:overlay`) | Pure-Kotlin outer-to-inner overlap hit-test priority, `revealProgress` center interpolation, and `1.35f` / `1.55f` hit-slop multipliers (Compose `Offset` stripped). |
| 2 | `feature/overlay-panels/src/main/java/com/slideindex/app/overlay/ringlauncher/RingAutoSelectTracker.kt` | `RingLauncherGeometry` / `RingLauncherOverlayView` (`:overlay`) | Pure-Kotlin one-way squared-distance origin latch (`dx*dx + dy*dy > slopPx*slopPx`) distinguishing stationary dwell from directional nudge. |
| 3 | `feature/overlay-panels/src/main/java/com/slideindex/app/overlay/ringlauncher/RingLauncherRenderer.kt` | `RingLauncherOverlayView` (`:overlay`) | Two-pass render order (highlighted slot on top), `SELECTION_SCALE = 1.18f`, dwell countdown ring, dashed empty-slot styling, and preview label placement. All draw objects hoisted to fields for zero per-frame allocations. |
| 4 | `app/src/main/java/com/slideindex/app/overlay/FloatingPointerRadialMenu.kt` | `RingLauncherGeometry` & `RingLauncherOverlayView` (`:overlay`) | 8-sector 12-o'clock clockwise polar hit-test (`sectorIndexAt`), `iconCenterForSlot`, and `addRingSector` arc path geometry. |
| 5 | `feature/overlay-panels/src/main/java/com/slideindex/app/overlay/dock/DockSpring.kt` | `CursorSpringPhysics` (`:overlay`) | Closed-form analytical critically-damped and underdamped spring integrators plus `rubberBandFold` overshoot curve (pure `kotlin.math`). |
| 6 | `feature/overlay-panels/src/main/java/com/slideindex/app/overlay/OverlayFloatSpringMotion.kt` | `CursorSpringPhysics` (`:overlay`) | Referenced `SNAP_STIFFNESS = 3000f` (`omega ≈ 54.8 rad/s`), job-cancel, and epsilon short-circuit patterns. Replaced Compose `AndroidUiDispatcher` with `Choreographer` + analytical `DockSpring`. |
| 7 | `app/src/main/java/com/slideindex/app/overlay/FloatingPointerTrailSampler.kt` | `CursorSpringPhysics` / `AirMouseCursorView` (`:overlay`) | Anchor + head trail sampling thresholds (`SIMPLE` / `HIGH_DETAIL`, 128-point cap). Re-implemented with a fixed-size primitive ring buffer for zero GC pressure. |
| 8 | `feature/overlay-panels/src/main/java/com/slideindex/app/overlay/FloatingPointerBounds.kt` | `AirMouseController` / `CursorSpringPhysics` (`:overlay`) | Piecewise `travelFractionFromSpeed`, continuous `pickCursorTravelPx` acceleration zone, smoothstep floor, deflection power curve, and screen clamping. |
| 9 | `feature/overlay-panels/src/main/java/com/slideindex/app/overlay/PointerTapEchoGuard.kt` | `CursorSpringPhysics` / `OverlayWindowManager` / `QuickToolsOverlayView` (`:overlay`) | 200 ms post-injection synthetic touch echo absorption (`ACTION_OUTSIDE` and radius check), updated to use monotonic `SystemClock.uptimeMillis()`. |
| 10 | `app/src/main/java/com/slideindex/app/overlay/OhoQuickToolsPanelState.kt` | `QuickToolsOverlayView` (`:overlay`) | `startLiveSync()`/`stopLiveSync()` lifecycle, `MEDIA_EMPTY_GRACE_MS = 1_500L` debounce, brightness `userAdjusting` + generation-counter feedback-loop guard, and API 33+ `RECEIVER_NOT_EXPORTED`. Shizuku/root helpers stripped. |
| 11 | `app/src/main/java/com/slideindex/app/overlay/OhoQuickToolsPanel.kt` | `QuickToolsOverlayView` (`:overlay`) | Proportional sizing (`0.62f` width capped at `252.dp`), white-on-dark translucent fallback (`0xE62D2D30`), specular border alphas, and `OhoSlider` drag-preview semantics restyled to AeroFlow AMOLED tokens. |
| 12 | `app/src/main/java/com/slideindex/app/overlay/MessageGlassMaterial.kt` | Liquid Glass UI components (`:ui`) | `MIN_TINT_ALPHA = 0.55f` contrast floor, opaque luminance-ramped text colors, `heightPx / 2f` pill corner clamp, and pure-Kotlin `tintColor` overload. |
| 13 | `app/src/main/java/com/slideindex/app/ui/miuix/MiuixGlassSegmentedTabRow.kt` | Liquid Glass segmented tabs & floating pill (`:ui`) | 3-tier progressive fallback (`scrollable` → `glass` gated on `contentUnderBar` → solid contour) and HWUI self-sampling recursion guard. External `miuix` KMP dependency was **not** imported. |

---

## 2. Phase 1–3 Dependencies (`gradle/libs.versions.toml`)

The following open-source libraries are declared in `gradle/libs.versions.toml`:

| Dependency / Group | Version | License |
| --- | --- | --- |
| **Kotlin / KotlinX Coroutines (`kotlinx-coroutines-core`, `-android`, `-test`)** | `2.0.21` / `1.9.0` | Apache-2.0 |
| **KotlinX Serialization JSON (`kotlinx-serialization-json`)** | `1.7.3` | Apache-2.0 |
| **AndroidX Core KTX (`androidx.core:core-ktx`)** | `1.15.0` | Apache-2.0 |
| **AndroidX Lifecycle (`runtime-ktx`, `runtime-compose`, `viewmodel-compose`, `service`)** | `2.8.7` | Apache-2.0 |
| **AndroidX Activity Compose (`androidx.activity:activity-compose`)** | `1.9.3` | Apache-2.0 |
| **AndroidX Navigation Compose (`androidx.navigation:navigation-compose`)** | `2.8.5` | Apache-2.0 |
| **Jetpack Compose BOM & Material 3 (`compose-bom`, `ui`, `ui-graphics`, `foundation`, `material3`, `material-icons-extended`, `ui-tooling`)** | `2024.12.01` | Apache-2.0 |
| **AndroidX CameraX (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`)** | `1.4.1` | Apache-2.0 |
| **Google MediaPipe Tasks Vision (`com.google.mediapipe:tasks-vision`)** | `1.5.0` | Apache-2.0 |
| **AndroidX Room (`room-runtime`, `room-ktx`, `room-compiler` via KSP `2.0.21-1.0.28`)** | `2.6.1` | Apache-2.0 |
| **AndroidX DataStore Preferences (`androidx.datastore:datastore-preferences`)** | `1.1.1` | Apache-2.0 |
| **JUnit 4 (`junit:junit`)** | `4.13.2` | EPL-1.0 |
| **AndroidX Test Ext JUnit (`androidx.test.ext:junit`)** | `1.2.1` | Apache-2.0 |
| **AndroidX Espresso Core (`androidx.test.espresso:espresso-core`)** | `3.6.1` | Apache-2.0 |

### MediaPipe Task Models (Build-Time Fetch)

Downloaded at build time from Google Cloud Storage (`storage.googleapis.com/mediapipe-models`), not committed to Git:

- `hand_landmarker.task` (float16, v1) — Apache-2.0
- `face_landmarker.task` (float16, v1) — Apache-2.0
- `pose_landmarker_lite.task` (float16, v1) — Apache-2.0

---

## 3. Compliance & Redistribution

Any redistribution or derivative work of AeroFlow—including modified APKs or network-accessible services built on AeroFlow source code—must comply with the terms of the **GNU Affero General Public License v3.0 (AGPL-3.0)** in [`LICENSE`](LICENSE), retain this `THIRD_PARTY_NOTICES.md` file, and preserve attribution to `qpst4/XGesture` and all dependencies listed above.
