# Changelog

All notable changes to **AeroFlow** are documented in this file.

## [1.5.2-dev] - 2026-12-23 (Design System, Two-Layer AGSL Liquid Glass & List Optimization)

### Added
- **Design System (`docs/DESIGN_SYSTEM.md`):** Documented AeroFlow's two-layer Liquid Glass model (functional vs. content layers), 4 dp spacing grid, concentric corner radii, typography scale, WCAG AA+ contrast targets, 7+1 theme catalog, and performance/motion rules.

### Changed
- **Two-Layer AGSL Rim Refraction (`LiquidGlassModifier.kt`):** Upgraded API 33+ AGSL `RuntimeShader` with normalized rounded-edge rim refraction offset, directional top-left specular rim highlight, and subtle bottom bounce sheen. Added `isFunctionalLayer` differentiation and size-keyed `RenderEffect` caching inside `graphicsLayer` (zero per-frame allocations).
- **Floating Pill Nav Chrome (`AeroFlowRoot.kt`):** Applied `liquidGlassSurface(..., isFunctionalLayer = true)` to floating pill bottom navigation bars.

### Performance
- **Virtualized List Keys & Content Types:** Added stable `key` and `contentType` parameters to every `LazyColumn` `item`/`items` block across `HomeScreen`, `GesturesScreen`, `CustomStudioScreen`, `ProfilesScreen`, and `SettingsScreen`.
- **Memoized Preview Brushes:** Cached `AppIconVariantCard` `Brush` instances with `remember(variant)`.

## [1.5.1-dev] - 2026-12-22 (Settings Crash Fix, AGSL Liquid Glass & Smoothness Overhaul)

### Fixed
- **Settings Page Crash & Lag:** Added positive-size guards to `aeroThemeBackdrop`, `hudCornerTicks`, and all `Canvas` draws (preventing `IllegalArgumentException: radius must be > 0` on zero-size transition frames), replaced eager 8-card nested `ThemeStudioCard` layout with a virtualized horizontal `LazyRow`, and removed the duplicate legacy `ThemeMode` picker from `SettingsScreen`.
- **Light/Dark Theme Contrast:** Unified `Phase4Components` and `CursorSettingsCard` under `LocalAeroThemeTokens.current` so every card, chip, and text label matches all 7 themes with crisp contrast.

### Added
- **Crash-Proof Liquid Glass Shader (`LiquidGlassModifier.kt`):** API 33+ AGSL `RuntimeShader` specular sheen & refraction tint (`GlassQuality.RICH`) wrapped safely in `runCatching`, with automatic zero-overhead gradient+rim fallback for API 28–32 and `GlassQuality.PERFORMANCE`.

### Performance
- Made `GlassCard`'s `animateContentSize()` opt-in (`animateResize = false`) to eliminate `LazyColumn` layout thrashing and streamlined `AeroFlowRoot` tab transitions to 200 ms GPU-friendly slide+fade.

## [1.5.0-dev] - 2026-12-22 (7-Theme UI Design System & Theme Studio)

### Added
- **Live-Switchable 7-Theme Design System (`AeroThemeEngine.kt`):** Implemented all 7 reference UI themes — **Botanical Glass**, **Cyber Telemetry** (with **Dark Holo**, **White Blueprint**, and **Cobalt Grid** sub-modes), **Obsidian Rail** (slim pure-black left icon rail with white active pill & bottom iridescent orb), **Tactile Clay**, **Solar Minimal** (warm sand-cream & sunset-orange radial glow orb), **Frosted Bento** (floating pill bar with circular center `+` action button), and **Bauhaus Paper** (warm off-white paper & ink-black hairlines) — plus the existing **AMOLED Glass** default fallback.
- **UI Theme Studio (`ThemeStudioCard.kt`):** Added a 2-column live mini-preview gallery in **Settings → Appearance → UI Theme Studio** with Cyber Telemetry variant switcher, **Animation Intensity** (`Full` / `Balanced` / `Reduced`), **Glass Quality** (`Rich` / `Performance`), **Accent Override**, and **Apply Theme to Floating Overlay** toggles persisted in DataStore.
- **Flagship Compose Animations & Budget-GPU Performance:** Applied `chrisbanes/skills` (`compose-animations`, `compose-performance`) — `updateTransition` synchronized nav animations, deferred `graphicsLayer` reads, lightweight `drawBehind` backdrops & HUD corner ticks (zero stacked blurs), and reduced-motion compliance.
- **Tests:** Added `sevenThemeSystemRoundTripsJson` in `Phase4ContractsTest`.

## [1.4.1-dev] - 2026-12-22 (Remove Auto-Pause)

### Removed
- **Sleep & Away Auto-Pause:** Disabled and removed the auto-pause gate from `AeroFlowGestureEngine`, defaulted `AppSettings.sleepGuardEnabled` to `false` (preserving DataStore/JSON backward compatibility), and removed the Sleep Guard UI card/badge from `SettingsScreen` and `HomeScreen`.

## [1.4.0-dev] - 2026-12-22 (Smoothness, Animations & 5 New Themes)

### Added
- **5 New Curated Themes:** Added `MIDNIGHT_OCEAN`, `CYBERPUNK_NEON`, `OBSIDIAN_ROSE`, `EMERALD_FOREST`, and `SOLAR_DUSK` to `ThemeMode`, wired in `AeroFlowTheme` and selectable with live color swatch dots in `SettingsScreen`.
- **Floating AMOLED Liquid Glass Pill Nav Bar:** Replaced the static bottom `NavigationBar` in `AeroFlowRoot` with a rounded glass pill bar featuring edge-to-edge `navigationBarsPadding()`, animated active pill tint, and spring-bounce icon scaling.
- **Smooth Shared-Axis Navigation Transitions:** Added directional `AnimatedContent` slide+fade+scale transitions between all 5 tabs and smooth scale+fade transitions for Fullscreen Live Monitor and Calibration Wizard.
- **Release Workflow Artifact Upload:** Updated `.github/workflows/release.yml` so every push to `main` both uploads `aeroflow-release-apks` as a workflow artifact and publishes APKs to the `latest` GitHub Release.

### Performance
- **Memoized Theme & GlassCard Allocations:** Wrapped `colorScheme` and `AeroGlassTokens` in `remember(...)` inside `AeroFlowTheme`, wired `optionalBlurEnabled` through `AeroFlowRoot`, and memoized `RoundedCornerShape` and gradient `Brush` objects in `GlassCard` with spring `animateContentSize()`.

## [1.3.1-dev] - 2026-12-22 (Cursor Upgrade & Enhanced Tracking Lines)

### Added
- **Desktop Classic Mouse Arrow & Custom Cursor:** Added `CursorSkin.CLASSIC_ARROW` (crisp desktop arrow pointer with tip hotspot at exact click coordinate, outline, glow, and press feedback) and `CursorSkin.CUSTOM` with 5 selectable shapes (`POINTER`, `DIAMOND`, `RING_DOT`, `CROSS_CIRCLE`, `TRIANGLE`), reusing `AirMouseCursorView` with zero allocations in `onDraw()`.
- **Cursor Settings Studio & Live Preview:** Added `CursorSettingsCard` in Settings with a real-time interactive tap/drag preview pad, all 6 cursor styles, 6 color swatches, and persisted DataStore sliders/toggles for size (`12–56 dp`), opacity (`20%–100%`), movement speed, sensitivity, auto-hide duration (`1–15 s`), trail, glow, and click ripple animation.
- **Enhanced Multi-Modal Tracking Lines & "GOT IT!" Lock Badge:** Upgraded `MultiModalOverlayCanvas` with pose vertical posture alignment centerline, head dead-zone ring & directional arrow vector, active emerald highlight lines, and a live `GOT IT • <gesture>` confirmation pill.
- **Tests:** Added JSON round-trip coverage for `CLASSIC_ARROW`, `CUSTOM`, `CustomCursorShape`, and all new cursor customization settings in `Phase4ContractsTest`.

## [1.3.0-dev] - 2026-12-22 (Phase 4)

### Changed
- **License:** Upgraded repository license to verbatim **GNU AGPL-3.0** (`LICENSE`) to match adapted `qpst4/XGesture` components, with full attribution in `THIRD_PARTY_NOTICES.md`.

### Added
- **XGesture Adaptation & Pro Air Cursor:** Adapted `CursorSpringPhysics` (`DockSpring` + `OneEuroFilter1D` + 150 ms pinch-click freeze + `TrailRingBuffer` + `PointerTapEchoGuard`), 4 `CursorSkin`s (`NEON_RING`, `MINIMAL_DOT`, `PRECISION_CROSSHAIR`, `GLASS_POINTER`), and `AutoHideAndBlacklistPolicy`.
- **Concentric Ring Launcher & Quick Tools:** Added 8-slice `RingLauncherGeometry` + `RingLauncherOverlayView` (zero draw allocations) and draggable frosted-glass `QuickToolsOverlayView` + `QuickToolsPanelState` (Volume/Brightness, Media Play/Pause/Seek, Screenshot, Tracker switcher, Air Mouse toggle).
- **Media Session Seek & Vendor Battery Survival:** Added `AeroFlowMediaListenerService` (`BIND_NOTIFICATION_LISTENER_SERVICE`) + `MediaSessionController` (accurate ±5/10/15/30 s seek with `KeyEvent` fallback) and `VendorBatterySurvival` detecting Realme/Oppo/ColorOS, Xiaomi/HyperOS, Vivo, OnePlus, Samsung, and Stock Android.
- **Sleep Guard & 3s Replay Debugger:** Added `SleepAwayGuard` FSM (4–15 s eye-closure default 6 s + 5 s away timer + one-tap Resume) and RAM-only circular `LandmarkReplayBuffer` (normalized landmarks only, zero video/photos saved).
- **AMOLED Liquid Glass UI Overhaul:** Added `MessageGlassMaterial`, `GlassSegmentedTabRow`, `NowPlayingMiniBar`, `SleepGuardResumeBadge`, `ReplayDebuggerCard` (with sparkline + one-tap "Tune Threshold"), `VendorBatterySurvivalCard`, `CursorSkinPicker`, Ring Launcher/Quick Tools triggers, and optional GPU blur toggle (OFF by default).
- **Tests & Docs:** Added unit tests for `:core`, `CursorSpringPhysics`, `RingLauncherGeometry`, `SleepAwayGuard`, `LandmarkReplayBuffer`, `MediaSessionController`, `VendorBatterySurvival`, and DataStore backup validation; updated `docs/RESEARCH.md`, `docs/LIMITATIONS.md`, `README.md`, and `.github/workflows/release.yml`.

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
