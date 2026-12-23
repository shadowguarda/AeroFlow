# AeroFlow Design System

AeroFlow uses a live-switchable multi-theme design system engineered for **mid-range Android hardware** (e.g., Helio G85, 4 GB RAM, `minSdk 28`, `compileSdk 35`) with flagship visual polish inspired by **two-layer Liquid Glass**, **Compose animation best practices**, and **zero-lag rendering**.

---

## 1. Two-Layer Liquid Glass Architecture

Following the Android Compose Liquid Glass specification (content layer vs. functional layer):

| Layer | Role | Surfaces | Material Treatment |
| :--- | :--- | :--- | :--- |
| **Functional Layer** | Navigation & transient controls floating *above* content | Floating pill bottom nav, Obsidian left rail, Quick Tools panel, top chrome | Translucent tinted surface, directional specular top/side rim highlight, subtle API 33+ AGSL rim refraction offset, concentric capsule radii |
| **Content Layer** | Readable information & interactive forms | Cards, settings groups, gesture lists, profile tiles, dialog sheets | Higher-opacity solid or soft-tinted surface (`>= 0.88` alpha on light/dark cards), hairline border, **no glass-on-glass stacking**, zero animated blur behind body text |

### Hardware & Mode Fallbacks
- **Rich mode (API 33+):** Optional AGSL `RuntimeShader` rim refraction & directional specular highlight via `RenderEffect`, strictly `runCatching`-guarded and executed on a single `graphicsLayer`.
- **Performance mode / API 28–32 / Reduced Motion / Battery Saver:** Clean `drawWithCache` / `drawBehind` alpha sheen + directional rim stroke using zero runtime shader cost and zero heap allocations per frame.

---

## 2. Spacing & Layout Grid

AeroFlow enforces a strict **4 dp base grid**:

| Token | Value | Usage |
| :--- | :--- | :--- |
| `spaceXs` | `4.dp` | Tight icon/label pairs, micro-badges |
| `spaceSm` | `8.dp` | Inner card row gaps, chip spacing |
| `spaceMd` | `12.dp` | Standard horizontal gaps between peer controls |
| `spaceLg` | `16.dp` | Screen horizontal gutter & card padding |
| `spaceXl` | `20.dp` | Section breaks inside lists |
| `space2xl` | `24.dp` | Hero card padding & major vertical breathing room |

### Edge-to-Edge System Bar Insets
- All root screens apply `statusBarsPadding()` and `navigationBarsPadding()` (or `Scaffold` inner padding + bottom floating chrome clearance).
- Floating pill nav bars reserve **bottom inset + 88 dp** scrolling padding inside every `LazyColumn` so no control or label is ever occluded by the navigation bar or system gesture handle.

---

## 3. Concentric Corner Radii

Inner corners nest mathematically inside outer corners (`innerRadius = max(0, outerRadius - padding)`):

| Surface | Default (`Liquid Glass` / `Frosted Bento`) | Sharp (`Cyber Telemetry` / `Bauhaus Paper`) | Soft (`Tactile Clay` / `Solar Minimal`) |
| :--- | :--- | :--- | :--- |
| Hero Card | `24.dp` | `4.dp`–`8.dp` | `28.dp` |
| Standard Card | `20.dp` | `4.dp`–`8.dp` | `22.dp` |
| Inner Control / Tile | `12.dp` | `2.dp`–`4.dp` | `14.dp` |
| Pill / Chip / Nav Bar | `999.dp` (Full Capsule) | `4.dp`–`8.dp` | `999.dp` |

---

## 4. Typography Scale

| Role | Size / Line Height | Weight | Tracking | Notes |
| :--- | :--- | :--- | :--- | :--- |
| `displayTitle` | `28.sp` / `34.sp` | `Bold` | `-0.5.sp` | Editorial headers (`Solar Minimal`, `Home` hero) |
| `screenTitle` | `22.sp` / `28.sp` | `SemiBold` | `-0.3.sp` | Top bar titles |
| `cardTitle` | `16.sp` / `22.sp` | `SemiBold` | `0.sp` | Card headings |
| `body` | `14.sp` / `20.sp` | `Normal` | `0.1.sp` | Descriptions & instructions |
| `label` | `12.sp` / `16.sp` | `Medium` | `0.3.sp` | Chips, tabs, toggles |
| `telemetryMicro` | `10.sp` / `14.sp` | `Medium` | `0.8.sp` | Monospaced FPS/latency badges & HUD ticks |

---

## 5. Contrast & Color Tokens (WCAG AA+)

Components **must never hardcode dark-only colors** (such as `#FFFFFF` text on `#0D0D0D` surfaces). Every color reads from `LocalAeroThemeTokens.current`:

- **Body text on surface:** minimum **4.5:1** contrast ratio (WCAG AA).
- **Large headings / active icons:** minimum **3.0:1** contrast ratio.
- **Secondary / muted captions:** `onSurfaceMuted` tuned per theme to stay legible on both light canvases (`Bauhaus Paper`, `Solar Minimal`, `Botanical Glass`, `White Blueprint`) and dark canvases (`AMOLED Liquid Glass`, `Obsidian Rail`, `Cyber Telemetry Dark Holo`, `Cobalt Grid`).
- **Semantic Accents:** `accent`, `accentSecondary`, `success`, `warning`, `error` adapt to the active theme and user accent override.

---

## 6. Theme Catalog (7+1 Themes)

1. **AMOLED Liquid Glass** — True `#000000` OLED canvas, subtle glass rim highlights, `#8B5CF6` & `#38BDF8` accents.
2. **Botanical Glass** — Soft sage/ivory frosted cards, translucent forest-green functional panels, black pill toggles.
3. **Cyber Telemetry** — Blueprint HUD with hairline borders, corner registration ticks, monospaced micro-labels, and sub-modes (**Dark Holo**, **White Blueprint**, **Cobalt Grid**).
4. **Obsidian Rail** — Slim left vertical icon rail in pure black with white active pill badge and subtle iridescent bottom orb.
5. **Tactile Clay** — Matte sage-gray and warm terracotta/amber soft clay palette with directional elevation shadows.
6. **Solar Minimal** — Warm sand-cream canvas, crisp white surfaces, matte-charcoal accent cards, soft sunset-orange glow orb.
7. **Frosted Bento** — Translucent warm ivory/taupe bento cards, specular rim highlights, floating pill bottom bar with center action button.
8. **Bauhaus Paper** — Off-white paper canvas (`#F6F4EE`), crisp ink-black (`#111111`) hairline borders, flat geometric pill tags.

---

## 7. Performance & Motion Rules

- **Deferred State Reads:** Read animated `State<Float>` / `ScrollState` values inside `graphicsLayer { }`, `drawBehind { }`, or `drawWithCache { }` — never in the composition phase.
- **Zero Per-Frame Allocations:** Cache `Brush`, `Path`, `Paint`, and `RuntimeShader` objects with `remember(...)` or `drawWithCache`.
- **Zero-Size Guards:** Always guard `Brush.radialGradient` / `Canvas` geometry so `radius >= 1f` and `size.minDimension > 0f`.
- **Virtualized Lists:** Every `LazyColumn` and `LazyRow` item supplies a stable `key` and `contentType`.
- **Motion Presets:** Respect `AnimationIntensity` (`Full`, `Balanced`, `Reduced`) and system accessibility reduced-motion flags. Use spring physics for press/release and tab indicator movement; avoid `animateContentSize` on large scrolling cards unless explicitly opted in.
- **Descriptive Labels:** Every `animate*AsState`, `updateTransition`, and `AnimatedContent` carries a descriptive `label`.
