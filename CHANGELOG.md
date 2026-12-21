# Changelog

All notable changes to **AeroFlow** are documented in this file.

## [1.1.0-dev] - 2026-12-21 (Phase 2)

### Added
- **App Icon Switcher & Generated Icons:** Added `scripts/generate_icons.py` (Python `Pillow 13.0.0`) generating 4 adaptive + Android 13+ monochrome + legacy mipmap icon sets (*Cosmic Black Hole* default from pixel-art source on `#000000`, *AMOLED Dark*, *Neon Glass*, *Minimal Mono*), wired to 4 `<activity-alias>` entries and `AppIconManager`.
- **Camera Engine:** Safe MediaPipe `Delegate.GPU` probe with automatic `Delegate.CPU` fallback, bounded 60-sample `p50`/`p95` inference latency percentiles, low-light detection, and gentle CameraX exposure compensation policy.
- **Gesture Engine:** Per-landmark 3D `OneEuroFilter` smoothing (21 filters per hand slot), `HysteresisGate` (`IDLE`/`ARMED`/`TRIGGERED`/`COOLDOWN`), `MotionEnergyGate`, inverse-variance-weighted static template matching, velocity-fused path-length-normalized Sakoe-Chiba DTW with idle-frame motion trimming, fingertip trail & pinch-distance ratio telemetry, and live multi-step FSM progress.
- **Overlay & Accessibility:** 150ms anti-jitter pinch cursor X/Y freeze window, sticky dead zone, velocity acceleration curve, `CursorStyle.NEON`, AMOLED Liquid Glass `FloatingControlPanelView`, and toggleable `HapticFeedbackHelper` ticks.
- **UI & Data:** True `#000000` AMOLED Liquid Glass theme polish, pulsing Home hero status ring, low-light hint banner, fingertip velocity trail & pinch-distance arc on `LiveSkeletonCanvas`, circular recording progress ring, real app icon badges in Profiles, `Appearance > App Icon` picker, Haptics toggle, and `p50`/`p95`/delegate/exposure diagnostics.

## [1.0.0-dev] - 2026-12-21

### Added
- Initial multi-module architecture (`:core`, `:camera-engine`, `:gesture-engine`, `:accessibility`, `:overlay`, `:data`, `:ui`, `:app`).
- Offline-first CameraX + MediaPipe `tasks-vision:1.5.0` Hand Landmarker pipeline (`hand_landmarker.task`).
- Built-in static poses, dynamic motions, experimental gestures, and Custom Gesture Studio (Static, Dynamic DTW, Multi-Step Sequence).
- `AeroFlowAccessibilityService`, `AeroFlowActionDispatcher`, `SmartScrollController`, and `ActionMappingResolver`.
- Room DB with starter profiles (Instagram, YouTube, Browser, Gallery, Global Default), DataStore settings, and schema-validated JSON backup/import/export.
- Privacy hardening stripping transitive `INTERNET`, `ACCESS_NETWORK_STATE`, and `FOREGROUND_SERVICE_DATA_SYNC` permissions.
- Documentation: `README.md`, `docs/RESEARCH.md`, `docs/LIMITATIONS.md`, `docs/SIGNING.md`, `CONTRIBUTING.md`, Apache-2.0 `LICENSE`.
