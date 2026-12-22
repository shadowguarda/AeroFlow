# AeroFlow Known Limitations & Android OS Constraints

AeroFlow is built strictly with public Android APIs (no root, no Xposed, no hidden APIs, no ADB-only privileges required for normal use). As a result, several real-world Android platform, hardware, and computer-vision constraints apply.

## 1. Accessibility & `dispatchGesture(...)` Restrictions

- **Protected windows (`FLAG_SECURE` / DRM / Banking / Lock Screen):**
  - Android blocks or suppresses accessibility gesture injection and screen observation on security-sensitive windows such as banking apps, password managers, credential prompts, DRM-protected video players (Widevine L1), and the keyguard/lock screen.
  - Some apps explicitly ignore synthetic touch events (`MotionEvent.FLAG_IS_ACCESSIBILITY_EVENT`) or disallow obscured touches.
- **No multitouch hardware parity:**
  - `AccessibilityService.dispatchGesture` synthesizes `GestureDescription` strokes with finite latency (typically 50–150 ms end-to-end including frame capture and inference). It is well suited for taps, swipes, scrolls, and media controls, **not** twitch gaming or low-latency drawing.
- **App compatibility:**
  - Certain fullscreen games, remote-desktop apps, or custom OpenGL/Vulkan canvases may not respond cleanly to dispatched strokes or may show anti-overlay warnings.

## 2. Background Camera Restrictions (Android 12–15)

- **Foreground service requirement:**
  - Android 12+ strictly restricts starting camera-using foreground services from the background. AeroFlow must be started by the user while visible (or via an explicit user interaction such as the Quick Settings Tile where permitted) and must declare `foregroundServiceType="camera"` with a persistent notification.
- **Android 14+ (API 34) & Android 15 (API 35):**
  - Starting a `camera` foreground service requires the `FOREGROUND_SERVICE_CAMERA` permission and runtime `CAMERA` permission already granted.
  - Users can tap the Android system **privacy chip** (green camera dot) or Quick Settings **Camera Access** toggle to cut camera access globally at any time; AeroFlow must handle silent/empty frames and camera revocation gracefully.
- **Single-camera contention:**
  - If another app (Camera, video call, face unlock) opens the front camera, Android revokes AeroFlow's camera session. AeroFlow pauses tracking and releases the camera cleanly until the user resumes.
- **Aggressive OEM battery killers:**
  - OEMs (Xiaomi/MIUI/HyperOS, Oppo/Realme/ColorOS, Vivo/Funtouch, Samsung One UI) may terminate long-running foreground services unless the user sets AeroFlow's battery usage to **Unrestricted**.

## 3. Special Permissions

- **`SYSTEM_ALERT_WINDOW` (Display over other apps):**
  - Required for the floating cursor, hold-progress ring, and quick-toggle pill. Users must grant it manually in System Settings. On some Android Go / restricted devices this permission is unavailable.
- **`WRITE_SETTINGS` (Modify system settings):**
  - Required to adjust screen brightness directly via gestures. Like overlays, it must be granted manually via the system settings screen (`ACTION_MANAGE_WRITE_SETTINGS`).
- **Screenshot (`takeScreenshot`, API 28+ / Global Action `GLOBAL_ACTION_TAKE_SCREENSHOT`):**
  - Global screenshot via `AccessibilityService` is only available on **Android 9 (API 28) and above**. Older devices cannot trigger screenshots through Accessibility without MediaProjection.
  - Screenshots of `FLAG_SECURE` windows fail or return blank content by OS design.
- **Volume & Media Control:**
  - Media play/pause/skip uses standard `AudioManager.dispatchMediaKeyEvent` / media session APIs. Some apps only respond when actively holding media focus.

## 4. Play Protect & Restricted Settings on Sideloaded APKs (Android 13+)

- **Android 13+ "Restricted Settings":**
  - When AeroFlow is installed from an APK outside Google Play (sideloaded), Android disables the **Accessibility Service** toggle by default with a *"Restricted setting — For your security, this setting is currently unavailable"* message.
  - Users must open **Settings → Apps → AeroFlow → ⋮ (top right) → Allow restricted settings**, authenticate (PIN/biometric), and then return to **Accessibility** to enable AeroFlow.
- **Google Play Protect warnings:**
  - Sideloaded apps that combine `CAMERA`, `SYSTEM_ALERT_WINDOW`, and `BIND_ACCESSIBILITY_SERVICE` frequently trigger Play Protect review warnings because those permissions are also abused by malware.
  - AeroFlow mitigates user risk by being **100% open source, offline-first (no `INTERNET` permission in the app manifest), and verifiable via reproducible builds**. Users must never grant Accessibility to untrusted forks.

## 5. Hardware, CPU & Thermal Constraints (e.g., MediaTek Helio G85)

- **Sustained CPU/GPU load:**
  - Continuous front-camera capture + MediaPipe Hand Landmarker inference draws significant power. On entry-to-mid-range SoCs such as the **MediaTek Helio G85** (2× Cortex-A75 @ 2.0 GHz + 6× Cortex-A55 @ 1.8 GHz, Mali-G52 MC2):
    - Expect higher battery drain during continuous active tracking.
    - Prolonged sessions in warm ambient environments can trigger thermal throttling after 10–20 minutes, reducing effective inference FPS and increasing gesture latency.
    - **Mitigations built into AeroFlow:** low-resolution analysis stream (e.g., `256×192` or `320×240`), adaptive idle frame-rate throttling when no hand is detected, immediate pause on screen-off/lock, and configurable CPU/GPU delegate selection with CPU fallback.
- **GPU delegate variance:**
  - `Delegate.GPU` is faster on many chipsets but can fail to initialize, leak memory, or produce driver glitches on some Mali/PowerVR GPUs and emulators. CPU (`Delegate.CPU`) is slower per frame but maximally compatible.
- **16 KB page-size / ABI support:**
  - Verify native `.so` compatibility from `com.google.mediapipe:tasks-vision` on target devices and `arm64-v8a` / `armeabi-v7a` ABIs before distributing release APKs.

## 6. Computer Vision, Lighting & Occlusion Limits

- **No depth sensor (monocular 2D RGB front camera):**
  - AeroFlow estimates "distance" heuristically from 2D palm span (wrist-to-MCP distance). Very large or small hands, or extreme wrist tilt, affect distance gating.
- **Low light & backlighting:**
  - Front cameras typically have small sensors and no flash. Dim rooms, strong backlighting (window/lamp behind the user), or colored RGB lighting degrade landmark stability and increase jitter or false negatives.
- **Occlusion & self-occlusion:**
  - Gestures requiring fine relative finger positions (e.g., **pinch**, **snap**, **OK**, or **three-finger navigation**) are unreliable when the palm is turned away from the camera, fingers overlap along the camera axis, or the hand is partially clipped by the camera's field of view (FOV).
- **Motion blur:**
  - Fast flicks/waves in low light produce motion blur that can temporarily drop landmarks from MediaPipe, causing missed triggers.
- **False positives (phantom triggers):**
  - Bystanders, faces/skin-toned backgrounds, or casual hand movement while typing/eating can resemble gesture poses. Always keep the **quick-toggle overlay pill** accessible or use **pause / screen-off** safeguards.

## 7. Dynamic Launcher Icon Refresh Delay

- **OEM launcher caching (`<activity-alias>`):**
  - Switching AeroFlow's app icon uses `PackageManager.setComponentEnabledSetting(..., DONT_KILL_APP)`. Some OEM launchers (MIUI/HyperOS, One UI, ColorOS, Nova/Lawnchair) cache shortcut icons aggressively and may take **2–10 seconds**—or require returning to the home screen or reopening the app drawer—before displaying the updated icon.
  - On certain launchers, pinning a shortcut or adding AeroFlow to a folder may temporarily reset its icon badge after an alias switch.

## 8. Phase 3 Multi-Modal & Preview Surface Constraints

- **Picture-in-Picture (PiP) limitations (API 26+):**
  - Native PiP requires Android 8.0 (API 26+), and `setAutoEnterEnabled(true)` is only available on **Android 12+ (API 31+)**; older devices must trigger PiP manually from `onUserLeaveHint()`.
  - Gesture navigation bars, OEM split-screen/floating-window overrides (MIUI/HyperOS, ColorOS), and launcher swipe-home animations can briefly clip, stall, or dismiss the PiP window.
  - Some OEMs allow users to disable PiP per-app in System Settings; AeroFlow cannot force PiP when disabled.
- **Fusion mode CPU, RAM, and thermal cost:**
  - Running `HandLandmarker` and `FaceLandmarker` concurrently increases CPU/GPU load, memory footprint, and battery drain compared to single-mode tracking.
  - On mid/low-range SoCs (e.g., **Helio G85 / Mali-G52 MC2, 4 GB RAM**), expect lower FPS and earlier thermal throttling in `FUSION` mode. AeroFlow mitigates this by running the secondary tracker on a reduced cadence (`secondaryCadenceDivisor`) and auto-throttling under `ThermalGuardState`.
- **Face Blendshapes low-light & eyewear sensitivity:**
  - Eye-blink, wink, and brow-raise blendshapes rely on fine eyelid and brow geometry. Dim lighting, strong screen glare on eyeglasses, heavy frames, hats, or off-axis camera angles can suppress blink confidence or cause asymmetric wink false positives.
  - Keep `blinkMinRefractoryMs` (default `220 ms`) enabled to avoid double-triggering on natural blinks.
- **Floating camera preview overlays (`SYSTEM_ALERT_WINDOW`):**
  - Displaying a live floating mini-monitor above other apps requires `SYSTEM_ALERT_WINDOW` and consumes additional GPU composition bandwidth on top of the active foreground app.
  - Some secure/banking apps and Android 12+ untrusted-touch protections may obscure, hide, or block touches passing behind overlays. Use the smallest comfortable mini-monitor size or disable it once gestures are calibrated.

## 9. Phase 4 Overlay, Media, Battery & Safety Guard Limitations

- **`NotificationListenerService` access & `MediaSession` seek reliability:**
  - Accurate ±5/10/15/30 s seek forward/backward requires `AeroFlowMediaListenerService` (`BIND_NOTIFICATION_LISTENER_SERVICE`). Users must explicitly grant **Notification Access** in System Settings.
  - Because `NotificationListenerService` exposes active notification metadata at the OS level, AeroFlow displays a plain-language privacy disclosure before requesting access and reads only active `MediaSession` playback state/metadata locally on-device (no `INTERNET` permission).
  - If Notification Access is **not** granted, AeroFlow falls back to `AudioManager.dispatchMediaKeyEvent` (`KeyEvent` media buttons), which cannot perform exact timestamp seeks on most players.
  - Even with Notification Access granted, some media apps do not publish `PlaybackState.ACTION_SEEK_TO` or expose accurate position/duration fields (e.g., live streams, certain web players, or DRM-restricted apps), so seek actions may be ignored or clamped by the target app.
- **OEM background battery restrictions (best-effort vendor intents):**
  - Aggressive background task managers on **Realme/Oppo (ColorOS)**, **Xiaomi/Redmi/POCO (MIUI/HyperOS)**, **Vivo (Funtouch/OriginOS)**, **OnePlus (OxygenOS)**, and **Samsung (One UI)** can kill long-running foreground services and revoke accessibility bindings despite `foregroundServiceType="camera"`.
  - Vendor-specific *Autostart* / *Unrestricted Battery* Settings intents vary across OEM ROM versions, regions, and Android releases, and may be renamed or removed without warning. AeroFlow's `VendorBatterySurvival` helper therefore treats vendor intents as **best-effort**, falling back gracefully to standard Android App Info / Battery Optimization settings when an intent cannot be resolved.
- **Optional real-time blur GPU cost (OFF by default):**
  - Real-time backdrop blur (e.g., `RenderEffect` / shader sampling) adds measurable GPU fill-rate and memory bandwidth overhead on mid-range hardware such as the **MediaTek Helio G85 (Mali-G52 MC2)**, especially when layered above live video or CameraX previews.
  - Optional blur is **OFF by default** in AeroFlow. The default rendering path uses a contrast-safe translucent AMOLED glass fallback (`#000000` base with translucent dark surfaces, `MIN_TINT_ALPHA = 0.55f`, and subtle specular top-edge borders) so UI responsiveness and battery life remain predictable.
  - Glass/blur surfaces must also guard against **HWUI self-sampling recursion** (sampling a backdrop that contains the glass view itself), which can crash the render thread.
- **Sleep & Away Guard limitations:**
  - `SleepAwayGuard` relies on front-camera `FaceLandmarker` eye-closure blendshapes and face presence detection. Accuracy depends heavily on ambient lighting, camera angle, eyewear glare, hats, distance, and unobstructed front-camera visibility.
  - It is a **convenience auto-pause feature only**—**not** a medical, drowsiness-detection, or driver/safety-critical system, and carries no medical or safety guarantees.
- **No Shizuku or root features ported:**
  - Although `qpst4/XGesture` includes Shizuku/root-backed quick tools (e.g., privileged system toggles and mobile-data controls), AeroFlow **does not** port or support any Shizuku, root, ADB-privileged, or hidden-API features. All Phase 4 tools operate strictly within public Android APIs.

