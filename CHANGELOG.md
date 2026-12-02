# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.6.4] - 2026-12-02

### Added
- **Touch-absorbing wake tap**: while the Virtual Privacy Screen shade is dimmed (`>= 15%` opacity), `PrivacyShade` absorbs the wake tap so buttons or links underneath are not accidentally pressed, immediately restores full brightness and resets the baseline, and re-enables normal touch pass-through for subsequent taps.

### Changed
- Hardened `.github/workflows/android-ci.yml`: added `lintDebug`, pinned all actions by full commit SHA, declared explicit `permissions: contents: read`, and added `concurrency` cancellation for non-`main` refs.

## [0.6.3] - 2026-12-01

### Changed
- Adjusted the **Angle sensitivity** curve so the `50%` default starts dimming at `30` deg and reaches fully private at `45` deg (`0%` = `45`..`60` deg, `100%` = `15`..`30` deg).

## [0.6.2] - 2026-11-30

### Changed
- Centered the **Angle sensitivity** default at `50%` (`20` deg start dimming, `40` deg fully private), with symmetric linear interpolation from `0%` (`32`..`56` deg) to `100%` (`8`..`24` deg).

### Fixed
- **Landscape left/right Tilt dimming**: `PrivacyTiltPolicy` now tracks the 3D screen-normal vector (`+Z_device` in world space), so rotation around the phone's X and Y axes dims 1:1 in both portrait and landscape while in-plane Z-axis rotation (portrait to landscape) stays clear.

## [0.6.1] - 2026-11-30

### Added
- **One-tap Quick Settings tile prompt**: added an **Add tile** button in **Settings -> Privacy screen** using `StatusBarManager.requestAddTileService` to add the **Privacy screen** Quick Settings tile directly to Android's swipe-down shade.

### Changed
- Replaced the filled tonal Settings button at the top right of the Home page with a larger borderless gear icon (`28.dp` in a `48.dp` touch target).

### Fixed
- **Tilt mode portrait-to-landscape stability**: `PrivacyTiltPolicy` now measures screen inclination relative to gravity (`acos(uz)`), so rotating the phone in-plane around the screen's Z axis (portrait to landscape while facing you) no longer triggers privacy dimming.

## [0.6.0] - 2026-11-30

### Added
- **Virtual Privacy Screen** with two modes selectable from an illustrated "How Privacy Screen Works" onboarding guide and Advanced settings:
  - **Tilt mode** (default, zero camera): uses `Sensor.TYPE_GAME_ROTATION_VECTOR` re-anchored on every screen tap to dim the lit panel smoothly as the phone tilts or rotates away, with zero camera usage and direct Quick Settings tile toggling.
  - **Camera mode** (optional, on-device front camera): runs a `FOREGROUND_SERVICE_TYPE_CAMERA` service with bundled offline ML Kit face detection and gyroscope-assisted Adaptive FPS (~2 fps while steady and facing, ramping to 15 fps on motion or dimming), onlooker blackout with 1.5 s hold, per-panel 2-second calibration, screen-off camera unbind, and automatic recovery after camera contention.
- **Gradual proportional dimming & tap-to-restore**: `PrivacyShade` (`TYPE_ACCESSIBILITY_OVERLAY`, no `TYPE_APPLICATION_OVERLAY` fallback) fades smoothly from `0%` in the clear deadzone to `100%` OLED black at steep angles, stays off on the lock screen (keyguard), respects panel scope (`Inner only`, `Cover only`, `Both`), and restores normal brightness immediately on any screen tap while resetting the baseline posture.
- **3D Privacy screen preview tab**: added a non-overlapping `Fold effect` | `Privacy screen` tab bar to `PreviewCard` showing folded and unfolded yaw/pitch dimming on a seamless 3D Pixel Fold model.
- **Quick Settings tile**: added `PrivacyScreenTileService` (toggles Tilt mode directly; stops Camera mode directly and opens Lumifold via `startActivityAndCollapse(PendingIntent)` to start).

### Changed
- Rearranged the home-page 2x2 toggle grid to **Fold effect** + **Full swipe** (Row 1) and **Live effect** + **Privacy screen** (Row 2), moving **Mirror effect** into Advanced settings.
- Updated `README.md` with the Privacy Screen section, limits, and 3D `privacy-screen.gif` animation, and added section 8 (Virtual Privacy Screen) to `docs/handbooks/architecture.md`.

## [0.5.3] - 2026-11-30

### Changed
- The README describes the app in one Features section with a short What's New, shows the logo and the fold preview in rounded frames, and shows the effect over apps on the 3D phone model.

### Fixed
- Folding shut on the Home screen no longer freezes the front screen on a dimmed wallpaper before cutting off the reveal: `FoldWallpaperService` now votes 60 Hz with `Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE` during active folds (preventing Android 17 SurfaceFlinger ARR from throttling the wallpaper surface to 1 Hz on wake), compensates display-switch frame stalls, and lets `FoldAccessibilityService`'s `FoldGlass` overlay drive the unlocked Home cover-screen reveal above Pixel Launcher so it matches the inner display and over-app behavior.

This release changes no opt-in capability, installer flag, or host surface.

## [0.5.2] - 2026-10-29

### Changed
- The README shows the Lumifold logo, app screenshots, the in-app 3D fold preview as an animation, and an illustration of the dimming sweep over apps.

### Fixed
- The 3D preview on the home page no longer stays frozen after the screen turns off and the phone is unlocked.

## [0.5.1] - 2026-10-29

### Added
- First-run setup prompt that opens the "display over other apps" and accessibility settings needed for the effect over apps, with a hint for Android's restricted-settings block on apps installed from a file.

### Changed
- Effect strength: 100% now draws what 150% drew in 0.5.0, and higher settings go stronger.
- Full swipe on Home uses the same sweep as the effect over apps, with blur: the cover is covered from its right edge until fully covered at 90 degrees, and the inner screen lights fully covered and clears from right to left by flat. Covered areas dim lightly and blur strongly, so the effect reads on bright and dark wallpapers alike.
- After a close from the inner screen, the cover comes up in the dimmed state Android's switch brings it up in and reveals the wallpaper on its own over 1.2 seconds, instead of waiting for the hinge.

### Fixed
- A fast fold no longer shows the next screen at the pose from before the panel switch for a second or two: the wallpaper keeps following the hinge through the switch.
- During rapid folds, the overlay no longer darkens the Home screen as if an app were open.

## [0.5.0] - 2026-10-28

This entry covers every change since 0.1.0; the 0.2.0 and 0.3.0 tags were cut without changelog entries.

### Added
- Full swipe, on by default and toggled on the home page: when a screen lights up at the panel switch, its outer third is dimmed, the middle third fades to lit, and a blur fades across the picture; opening slides this off toward the outer edge and closing plays it back, on both screens, with the picture kept in place.
- Effect over apps: an optional accessibility service draws a soft dimming sweep over the open app on both screens and keeps the cover on until about 90 degrees while opening, as on Home.
- Hold and finish: a hinge held still keeps the effect for 2 seconds, then finishes it over 1.2 seconds; folding back the other way by 10 degrees starts a new fold, and a slow panel switch restarts the hold when the new panel shows.
- Per-panel effect ranges: a close hands over to the cover near 45 degrees, with the inner screen reaching full effect and the cover starting from it.
- Mirror effect option (off by default): both halves of the inner screen move with the Duo Frost fold.
- Shattered Glass opening effect (13 in total).
- 234 designs in eleven categories, including 63 real video loops for landscapes, cities, space and scenes, hosted on the `media-v1` release and downloaded on demand, plus new Paris, Tokyo, Empire State, Giza and Sphere stills.
- Signed release builds from a git-ignored `keystore.properties`.
- Six more opening effects: Ripple, Mosaic, Crystal, Color Bloom, Zoom Burst, Silk Wave (12 in total), shown as a grid with rendered previews.
- Living motion for photos: liquid-glass flow for abstract photos, light pulses for the circuit texture.
- Wallpaper detail page with live and opening previews, Dynamic or Static choice, back and apply buttons, and predictive back.
- Critically damped spring for hinge smoothing.
- Duo Frost effect modeled on the iPhone Duo reconstruction: shared image plane with inverse perspective, `sin(angle) * d^3` edge blur, separate brightness curves per panel.
- Five more opening effects: Fluted Glass, Aperture, Dawn, Window, Prism Edge, plus a strength setting.
- Cover display keep-awake while opening (Android 16 BookStyleDeviceStatePolicy) through a bounded screen wake lock, built into the fold effect.
- 20 generative AGSL wallpapers rendered at native resolution across six categories, with band-limited blur.
- Gaussian blur pyramid for photo wallpapers.
- Display-switch angle diagnostics recorded by the engine and shown in the app.
- New app icon from the supplied artwork, with a themed monochrome layer.

### Changed
- On Home the wallpaper draws the fold effect live; the overlay runs only over apps, which removes a late pop to blur and a jump when a frozen video frame gave way to the live clip.
- Home page toggles are Fold effect, Live effect, Full swipe and Mirror effect (Live motion renamed to Live effect); Pause on Battery Saver, effect strength, permissions and diagnostics moved to Advanced settings. Mirror effect is unavailable while Full swipe is on.
- Turning the live effect off shows each clip's still poster instead of a paused frame.
- Toolchain: Android Gradle Plugin 9.5 with built-in Kotlin, Kotlin 2.4.21, Gradle 9.8.2, compile and target SDK 37, Compose BOM 2026.09.00.
- Duo Frost follows Apple's model: half the blur, shade that falls into black at the free edge, black wedges where rays miss the picture, and the inner display's eye over the crease.
- Drawn landscapes (Aurora Veil, Sahara, Moonlit Dunes, Still Sea) moved to a new Illustrated category; added Pale Fog to Minimal.
- Removed the displacement-based nature motion and its motion maps; landscape photos are still images until video footage replaces them.
- Renamed the app and repository to Lumifold; application ID and packages are now `com.lumifold.wallpaper`.
- Generative scenes move visibly faster (10 to 30 second cycles); ribbons flow along their length, dunes gain blowing sand and clouds, the sea gains rolling swell.
- App thumbnails are rendered once into cached bitmaps instead of re-running shaders on every frame.
- The preview angle readout moved out of the animation area.
- App UI rebuilt in Jetpack Compose with a 3D book-fold preview that renders the real shader, effect cards, category chips without emoji, and a two-pane layout on wide screens.
- Minimum SDK raised from 31 to 33 (AGSL).
- Photo catalog renamed to match the actual image content.

### Removed
- Screen capture: the per-fold window screenshots, the wallpaper copy behind Home icons and the MediaProjection service. The accessibility service no longer takes screenshots or reads window content, and both foreground-service permissions are gone.
- The low-battery pause and the separate "Keep cover on while opening" switch.
- 54 unused resources (about 20 MB).
- White gradient overlays that imitated frost, the touch ripple, and the pixel-warping motion that produced glare-like artifacts.
- Five 1024 px photos and two mislabeled or duplicate photos.
- Legacy launcher PNGs, XML layouts, and the unused AppCompat, Material Components, ConstraintLayout and WindowManager dependencies.

### Effect Over Apps

- Activation: open Lumifold, tap the gear for Advanced settings, then turn on "Allow display over other apps" and "Lumifold accessibility" (each opens the Android settings page where you select Lumifold).
- Validation: open an app on the cover and unfold the phone; the cover stays on until about 90 degrees and a dimming sweep follows the hinge on both screens.
- Rollback: turn either setting off in the same place, or turn off Fold effect on the home page; nothing else is written to the device.
- Authority: the service takes no screenshots, reads no window content (accessibility capabilities 0), and receives no touch coordinates from other apps; it only dims the screen while the hinge moves and holds a screen wake lock up to your screen timeout.
- Docs: [Effect Over Apps](README.md#effect-over-apps) and [docs/handbooks/architecture.md](docs/handbooks/architecture.md#7-effect-over-apps).

## [0.1.0] - 2026-10-23

### Added
- Native `WallpaperService` engine (`FoldWallpaperService`) providing dynamic live wallpaper capabilities.
- Real-time physical hinge angle detection via `Sensor.TYPE_HINGE_ANGLE` (0° to 180°).
- GPU-accelerated blur pipeline using Android 12+ `RenderEffect.createBlurEffect`.
- Low-pass smoothing filter in `HingeSensorObserver` to prevent physical mechanical jitter.
- Multi-theme vector artwork catalog:
  - Landscapes: Cyber Aurora, Dunes Horizon.
  - Geometric: Prismatic Crystal, Material Matrix.
  - Minimal: OLED Ambient Rings, Clean Polar.
- Interactive customizer and preview activity (`MainActivity`) with a 0° to 180° fold simulator slider and native Live Wallpaper Picker intent dispatch.
- Dual-display in-memory bitmap cache for seamless cover-to-inner screen handoff.
- Strict battery safeguards unregistering sensors and clearing handlers on screen power-down.
- Unit test suite (`HingeMathTest`, `WallpaperRepositoryTest`, `FoldLifecycleTest`).
- GitHub Actions automated CI workflow (`.github/workflows/android-ci.yml`).
- Project governance documentation, architecture handbook, and manual QA checklist.
