# Changelog

All notable changes to **AeroFlow** are documented in this file.

## [1.2.0-dev] - 2026-12-22 (Phase 3)

### Added
- **Multi-Modal Tracking:** Added `TrackingMode` (`HAND`, `HEAD`, `FACE_EXPRESSION`, `POSE`, `FUSION`), 20 new built-in Head/Face/Pose gestures, `FaceLandmarkerRunner` + `HeadPoseEstimator`, `PoseLandmarkerRunner`, `TrackerRouter` (lazy runner lifecycle), `FusionCadenceScheduler`, `ThermalAndBatteryGuard`, and `ModelAssetChecker`.
- **Offline Model Bundles:** Added `scripts/download_models.sh` fetching all 3 verified Apache-2.0 MediaPipe float16 models (`hand_landmarker.task` 7.46 MiB, `face_landmarker.task` 3.58 MiB, `pose_landmarker_lite.task` 5.51 MiB; ~16.55 MiB combined) and updated CI/release workflows.
- **Unified Movement Catcher:** Added `HeadPoseGestureClassifier` (with `recenter()`), `FaceExpressionClassifier` (with `220ms` blink refractory guard), `PoseGestureClassifier` (including posture guard), `VelocityAndAccelerationEstimator`, `TemporalConfirmationWindow`, `IntentClutchGate`, `ContextAwareCooldownPolicy`, and `SignalQualityMeter`.
- **Live Monitor, Mini-Monitor, PiP & QS Tile:** Single shared CameraX `PreviewView` surface supporting Embedded Home card, YouTube-style Fullscreen Monitor (portrait/landscape, auto-hide HUD, `Fit`/`Fill`, `Mirror`, layer chips), `FloatingMonitorView` overlay, native Android PiP on `MainActivity`, and `AeroFlowTileService` Quick Settings Tile.
- **Hands-Free Presets & UI:** Added **Cooking/Eating**, **Reading**, and **Workout** presets (`HandsFreePresets`), Room DB v2 (`preferredTrackingMode`), 5-step Calibration Wizard with 3s "Look Straight" head calibration, and `MultiModalOverlayCanvas`.
- **Docs:** Added `docs/PHASE3_ARCHITECTURE.md` and updated `docs/RESEARCH.md`, `docs/LIMITATIONS.md`, and `README.md`.

## [1.1.0-dev] - 2026-12-21 (Phase 2)

### Added
- **App Icon Switcher & Generated Icons:** Added `scripts/generate_icons.py` (Python `Pillow 13.0.0`) generating 4 adaptive + Android 13+ monochrome + legacy mipmap icon sets (*Cosmic Black Hole* default from pixel-art source on `#000000`, *AMOLED Dark*, *Neon Glass*, *Minimal Mono*), wired to 4 `<activity-alias>` entries and `AppIconManager`.
- **Camera Engine:** Safe MediaPipe `Delegate.GPU` probe with automatic `Delegate.CPU` fallback, bounded 60-sample `p50`/`p95` inference latency percentiles, low-light detection, and gentle CameraX exposure compensation policy.
- **Gesture Engine:** Per-landmark 3D `OneEuroFilter` smoothing, `HysteresisGate`, `MotionEnergyGate`, inverse-variance-weighted static template matching, velocity-fused path-length-normalized Sakoe-Chiba DTW with idle-frame motion trimming, fingertip trail & pinch-distance ratio telemetry, and live multi-step FSM progress.
- **Overlay & Accessibility:** 150ms anti-jitter pinch cursor X/Y freeze window, sticky dead zone, velocity acceleration curve, `CursorStyle.NEON`, AMOLED Liquid Glass `FloatingControlPanelView`, and toggleable `HapticFeedbackHelper` ticks.
- **UI & Data:** True `#000000` AMOLED Liquid Glass theme polish, pulsing Home hero status ring, low-light hint banner, fingertip velocity trail & pinch-distance arc on `LiveSkeletonCanvas`, circular recording progress ring, real app icon badges in Profiles, `Appearance > App Icon` picker, Haptics toggle, and `p50`/`p95`/delegate/exposure diagnostics.

## [1.0.0-dev] - 2026-12-21

### Added
- Initial multi-module architecture (`:core`, `:camera-engine`, `:gesture-engine`, `:accessibility`, `:overlay`, `:data`, `:ui`, `:app`).
- Offline-first CameraX + MediaPipe `tasks-vision:1.5.0` Hand Landmarker pipeline.
- Built-in static poses, dynamic motions, experimental gestures, and Custom Gesture Studio.
- `AeroFlowAccessibilityService`, `AeroFlowActionDispatcher`, `SmartScrollController`, and `ActionMappingResolver`.
- Room DB with starter profiles, DataStore settings, and schema-validated JSON backup/import/export.
- Privacy hardening stripping transitive `INTERNET`, `ACCESS_NETWORK_STATE`, and `FOREGROUND_SERVICE_DATA_SYNC` permissions.
