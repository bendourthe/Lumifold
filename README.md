<p align="center">
  <img src="docs/assets/readme/logo.png" width="120" alt="Lumifold logo: a half-open foldable phone with a glowing hinge">
</p>

<h1 align="center">Lumifold</h1>

<p align="center">Hinge-driven live wallpapers for book-style Android foldables<br>
<a href="https://github.com/bendourthe/lumifold/releases/latest">Download the latest APK</a></p>

<p align="center">
  <img src="docs/assets/readme/fold-preview.gif" width="360" alt="The in-app 3D preview: the phone closes to its cover screen and opens flat again, with the Full swipe effect following the hinge">
</p>

Live wallpaper for book-style Android foldables (Pixel Fold, Pixel 9 Pro Fold and later). It recreates the iPhone Duo frosted-glass opening effect, adds twelve more hinge-driven transitions, and brings every wallpaper to life with slow, natural motion. Each frame maps the real hinge angle to an AGSL shader, so the effect follows your hand instead of playing a canned animation. Lumifold also comes with **Lumifold Flow**, an animated watch face for the Pixel Watch (see [Watch Face](#watch-face)).

## Features

<p align="center">
  <img src="docs/assets/readme/fold-stages.png" width="720" alt="Three stages of a fold in the 3D preview: closed on the cover screen, opening with the inner screen still covered, and fully open">
  <br><sub>Closed on the cover, opening with Full swipe still covering the inner screen, and fully open</sub>
</p>

- **Thirteen opening effects**: Duo Frost, Shattered Glass, Fluted Glass, Crystal, Prism Edge, Aperture, Dawn, Window, Ripple, Mosaic, Color Bloom, Zoom Burst and Silk Wave. A critically damped spring smooths the hinge so the effect glides through the sensor's steps.
- **Duo Frost**: the iPhone Duo model, following Apple's own demo as reverse-engineered by [juejin](https://juejin.cn/post/7688737629098999843) and the [Empirical Health](https://www.empirical.health/blog/why-iphone-duo-fold-animation-works/) reconstruction. Both displays sample one fixed picture behind the glass; as a panel lifts, blur and shade grow toward its free edge until it falls into black, and rays that miss the picture show black wedges.
- **Full swipe** (on by default): a soft front crosses each screen from right to left. The cover is dimmed and blurred behind it until it is fully covered at 90 degrees, and the inner screen lights fully covered and clears by flat. Closing plays it back, and the picture never moves.
- **Each screen matches its own range**: opening hands over to the inner screen at 90 degrees and closing hands back to the cover near 45 degrees, with the full effect on both sides of each switch.
- **Hold and finish**: a hinge held still keeps the effect for 2 seconds, then finishes it over 1.2 seconds; folding back the other way starts a new fold. After a close, the cover comes up covered and reveals the wallpaper by itself.
- **Effect over apps** (optional): with an app open, a soft dimming sweep follows the fold on both screens, drawn live without screenshots. The app offers to set it up on first launch. See [Effect Over Apps](#effect-over-apps).
- **Virtual Privacy Screen** (optional): an on-device attention gate that blacks out the lit panel when you look away or when a second face turns toward the screen. See [Privacy Screen](#privacy-screen).
- **Live effect**: generative designs animate natively, abstract photos flow like slow liquid glass, and landscapes, cities and space scenes play real video loops. Turn the live effect off to show each design's still poster.
- **234 designs in eleven categories**: GPU-rendered generative scenes at the display's native resolution, photographs, and 63 video loops hosted on the project's `media-v1` release and downloaded on demand.
- **Home page toggles**: Fold effect, Full swipe, Live effect and Privacy screen in a clean 2x2 grid, plus a `Fold effect` | `Privacy screen` 3D preview switcher. Advanced settings hold effect strength (25 to 150 percent), Pause on Battery Saver, Mirror effect, Privacy screen mode/sensitivity/calibration, over-apps permissions, and diagnostics.
- **Cover display stays on while opening** (Android 16 and later). See [Cover Display](#cover-display).
- **Diagnostics**: the app reports the live hinge angle and the angles at which your device switched displays.
- **Lumifold Flow watch face** for the Pixel Watch: animated light patterns, weather, Fitbit stats and Flashlight and Home buttons, linked from the watch button at the top of the app. See [Watch Face](#watch-face).

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/assets/readme/app-home.jpg" width="160" alt="Home page with the Fold effect, Live effect, Full swipe and Mirror effect toggles above the 3D preview"><br><sub>Home page</sub></td>
    <td align="center"><img src="docs/assets/readme/app-effects.jpg" width="160" alt="Grid of the thirteen opening effects with rendered previews"><br><sub>Opening effects</sub></td>
    <td align="center"><img src="docs/assets/readme/app-gallery.jpg" width="160" alt="Wallpaper gallery filtered by category and by live or still designs"><br><sub>Wallpaper gallery</sub></td>
    <td align="center"><img src="docs/assets/readme/app-detail.jpg" width="160" alt="Wallpaper detail page with a live preview and a Dynamic or Static choice"><br><sub>Wallpaper detail</sub></td>
    <td align="center"><img src="docs/assets/readme/app-settings.jpg" width="160" alt="Advanced settings with effect strength, Pause on Battery Saver, the over-apps permissions and diagnostics"><br><sub>Advanced settings</sub></td>
  </tr>
</table>

## What's New in 0.7.4

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/watch-pattern-aurora-dark.webp"><img src="docs/assets/readme/watch-pattern-aurora-light.webp" width="300" alt="Lumifold Flow recorded on a Pixel Watch 5, shown in a watch case: aurora lines circling behind the time, weather, Fitbit stats, heart rate and the Flashlight and Home buttons"></picture>
</p>

- **Watch face 0.3.0**: still versions of every pattern (**Still aurora**, **Still glow**, **Still comets** and **Still ripples**), a static **Halo** pattern with soft arcs of light around the edge, and **Black**, a plain black background.
- **Watch face 0.2.0**: a **Still** pattern for a background that does not move, and an **Always-on brightness** option (Bright, Dim, or Dimmer, the default) that dims the always-on date and time to save battery.
- **Watch face page** in the phone app (0.7.1), opened from the watch button next to the settings gear: install steps and a button that opens the latest release, where the watch face APK is published. Watch face and Advanced settings now close with an X at the top right.
- **Lumifold Flow watch face** for the Pixel Watch, new in 0.7.0: four animated light patterns, animated weather, air quality, chance of rain, Fitbit calories, steps and distance, heart rate in zone colors, and Flashlight and Home buttons that work right after install. See [Watch Face](#watch-face).

Earlier releases: [CHANGELOG.md](CHANGELOG.md).

## Cover Display

Android decides which display is on, not the wallpaper. On Android 16 and later, book-style foldables that use `BookStyleDeviceStatePolicy` switch to the inner display as soon as the hinge moves, unless a screen wake lock is held; then the device stays CLOSED (cover on) until about 90 degrees. Lumifold holds that lock as part of the fold effect: the wallpaper holds it on Home, and the accessibility service holds it over apps. The lock is re-armed by touches and expires one second before your screen timeout. When closing, Android hands over to the cover below about 45 degrees, and no app can change either angle. On older Android versions the system switches immediately; the inner display still runs its half of the effect.

`FLAG_KEEP_SCREEN_ON` only applies to a foreground activity window, and `WindowAreaController` (rear display and dual screen) only works for a foreground activity on an already-open device, so neither can serve a home-screen wallpaper.

## Effect Over Apps

On Home, the wallpaper draws the effect itself. Over an app, the optional Lumifold accessibility service and the "display over other apps" permission draw a dimming sweep above the app while the hinge moves. The app offers to set both up on first launch, and Advanced settings keep the switches. Lumifold takes no screenshots and does not read window content. Android can blur another app only in uniform rectangles, whose hard edges would cut across the sweep, so apps are dimmed rather than blurred.

<p align="center">
  <img src="docs/assets/readme/over-apps-fold.gif" width="360" alt="The 3D phone model folding with Lumifold's own pages on its screens: the cover darkens from its right edge until 90 degrees, then the inner screen starts dark and clears from right to left by flat">
  <br><sub>Rendered with the 3D preview's geometry and the app's dimming formula, at the default strength with Full swipe on</sub>
</p>

## Privacy Screen

Virtual Privacy Screen dims the lit display gradually as the viewing angle widens, similar to a physical privacy film, and restores full brightness immediately whenever you tap the screen (resetting your baseline posture). Two modes are available from the home-page guide and Advanced settings:

<p align="center">
  <img src="docs/assets/readme/privacy-screen.gif" width="360" alt="The app's 3D Pixel Fold model turning left, right, up and down while folded, then unfolding and turning again: its screen dims to black as the viewing angle widens and clears when it faces you">
  <br><sub>Recorded from the app's Privacy screen preview: the screen dims as the viewing angle widens, folded and unfolded</sub>
</p>

- **Tilt mode** (default, zero camera): uses Android's 3D motion sensor (`TYPE_GAME_ROTATION_VECTOR`) re-anchored on every screen tap. No camera permission, no green camera indicator, and negligible battery impact. Because it tracks phone orientation rather than faces, it does not detect onlookers if the phone stays still.
- **Camera mode** (optional, on-device front camera): runs bundled offline ML Kit face detection with gyroscope-assisted Adaptive FPS (~2 fps while steady and facing, ramping to 15 fps on motion or dimming) to track your actual viewing angle and black out when a second face turns toward the screen. No image is ever stored, logged, or sent off the device, and Android's green camera indicator and persistent notification (Pause and Stop actions) remain visible while active.

Limits:
- Neither mode narrows the display's hardware viewing angle; for true optical side-angle blocking while you look at the screen, use a louver privacy film.
- Camera mode does not perform owner face recognition and does not detect onlookers outside the front camera's field of view.
- Android does not allow camera foreground services to restart automatically after a reboot or process death; open Lumifold and tap the toggle to resume Camera mode.

## Watch Face

<p align="center">
  <img src="docs/assets/readme/watch-face.png" width="340" alt="Lumifold Flow on a Pixel Watch 5: animated weather with air quality and chance of rain on either side, the date above a large digital time with small seconds, calories, steps and distance in one row below, heart rate between flashlight and Home buttons, and a battery bar along the bottom, on black">
  <img src="docs/assets/readme/watch-face-ambient.png" width="340" alt="Lumifold Flow in always-on mode: date and time on black">
</p>

**Lumifold Flow** is a Wear OS watch face for the Pixel Watch (Watch Face Format 4, Wear OS 6 and later). A slow light pattern moves across its black background while the weather, your Fitbit stats and two shortcut buttons sit around a large digital time. Always-on mode shows only the date and time, larger, on black.

### Patterns

<table>
  <tr>
    <td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/watch-pattern-aurora-dark.webp"><img src="docs/assets/readme/watch-pattern-aurora-light.webp" width="200" alt="Aurora lines pattern recorded on the watch, shown in a watch case: thin teal strands circling the face like a northern light"></picture><br><sub>Aurora lines (default)</sub></td>
    <td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/watch-pattern-glow-dark.webp"><img src="docs/assets/readme/watch-pattern-glow-light.webp" width="200" alt="Soft glow pattern recorded on the watch, shown in a watch case: blurred pools of colored light drifting behind the time"></picture><br><sub>Soft glow</sub></td>
    <td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/watch-pattern-comets-dark.webp"><img src="docs/assets/readme/watch-pattern-comets-light.webp" width="200" alt="Comets pattern recorded on the watch, shown in a watch case: bright heads with fading tails orbiting the face"></picture><br><sub>Comets</sub></td>
    <td align="center"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/watch-pattern-ripples-dark.webp"><img src="docs/assets/readme/watch-pattern-ripples-light.webp" width="200" alt="Ripples pattern recorded on the watch, shown in a watch case: rings of light spreading outward from the center"></picture><br><sub>Ripples</sub></td>
  </tr>
</table>

Each pattern comes in six color schemes: Northern (teal, the default), Midnight, Lagoon, Dusk, Orchid and Graphite. For a background that does not move, **Still aurora**, **Still glow**, **Still comets** and **Still ripples** freeze each pattern at one moment, **Halo** draws soft arcs of light around the edge, and **Black** is a plain black background.

### On the Face

- **Time and date**: the time always shows four digits (02:28), with seconds as small faded digits beside it, as a ring that sweeps around the edge, or not at all. Tapping the time opens Alarms, and tapping the date opens Calendar.
- **Weather**: an animated icon for each condition (turning sun, twinkling night sky, drifting clouds, rain, snow, lightning, fog and wind) next to the temperature, in °F with °C beneath it by default. Tapping it opens Google Weather.
- **Air quality and chance of rain**: on either side of the weather. Air quality turns yellow, then red, when the reading is high, and tapping it opens its page in Google Weather. Tapping the rain value opens the main forecast, because Google Weather offers no way to open its precipitation page directly.
- **Calories, steps and distance**: one row from Fitbit below the time.
- **Heart rate**: from Fitbit, between the two buttons, in the Google Health zone colors: blue for Light, yellow for Moderate, orange for Vigorous and red for Peak. The zones follow Google's heart rate reserve formula, with the age range set in the editor and a resting heart rate of 65. Tapping it opens Fitbit's heart rate screen.
- **Flashlight and Home buttons**: the Flashlight button opens the watch's Flashlight through a small data source built into the face (the Flashlight app has none of its own), and the Home button opens Google Home.
- **Battery**: a bar with the percentage under it, red at 15% or less. Tapping it opens the battery screen.

### Customize

Long-press the face and tap **Customize** to change:

- **Pattern** and **Colors**: the four animated patterns, their four still versions, Halo or Black, and the six color schemes shown above.
- **Accent**, **Time color** and **Date color**: White, Ice, Aqua (the accent and date default), Mint, Amber, Rose or Lilac.
- **Time font** and **Date font**: Oxanium (the time default), Tektur, Outfit (the date default), Google Sans, Sora, Space Grotesk, Orbitron, DM Serif or JetBrains Mono.
- **Text effect**: Soft shadow, 3D lift, Glow or Flat.
- **Time format**: Match phone, 12-hour or 24-hour.
- **Temperature**: °F then °C, °C then °F, °F only, or °C only.
- **Seconds**: Small digits, Ring or Off.
- **Always-on brightness**: Bright, Dim or Dimmer (the default), for the date and time shown while the screen is in always-on mode.
- **Age for heart zones**: six ten-year ranges from 21 to 80, with 41 to 50 as the default.
- **Data sources**: heart rate, calories, steps and distance can show another data source, and the Flashlight and Home buttons can open another app. Weather, air quality and chance of rain are fixed.

### Install

The face is shared as an APK on the [latest release](https://github.com/bendourthe/lumifold/releases/latest), not on the Play Store, and the Lumifold phone app links to it from the watch button at the top of its home page. Android phones cannot install apps on a watch outside the Play Store, so the install runs once from a computer with [Android platform tools](https://developer.android.com/tools/releases/platform-tools):

1. Download `lumifold-watchface.apk` from the latest release.
2. On the watch, open **Settings > System > About > Versions** and tap **Build number** seven times to turn on Developer options.
3. Open **Settings > Developer options**, turn on **ADB debugging** and **Wireless debugging**, then tap **Pair new device** to show a pairing code and an address.
4. On the computer, in the folder holding the APK, run `adb pair ADDRESS` and enter the pairing code, then `adb connect ADDRESS` with the address shown under Wireless debugging, then `adb install lumifold-watchface.apk`.
5. On the watch, long-press the face, swipe to **Lumifold Flow** (or tap **Add** and find it), and tap it. Turn Wireless debugging off again when you are done.

### Build the Face

`python tools\watch_face.py` regenerates the face's layout, art and fonts, and `.\gradlew.bat :watchface:assembleDebug` writes `watchface\build\outputs\apk\debug\watchface-debug.apk`. `assembleRelease` signs the release APK with the same `keystore.properties` as the phone app. Besides the layout, the APK holds one small data source for the Flashlight button, which is why it is shared as an APK download: the Play Store requires watch faces without code. `adb install -r` updates the face and keeps its settings. Icons are from [Material Symbols](https://github.com/google/material-design-icons) (Apache 2.0), and the fonts Oxanium, Tektur, Outfit, Sora, Space Grotesk, Orbitron, DM Serif Display and JetBrains Mono are from [Google Fonts](https://fonts.google.com) (SIL Open Font License 1.1).

## Build

Requirements: JDK 17 and the Android SDK (compile and target SDK 37). The minimum Android version is 13 (API 33) for AGSL.

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

The APK is written to `app\build\outputs\apk\debug\app-debug.apk`. Install it, open Lumifold, pick an opening effect, tap a wallpaper, then tap **Apply**.

A signed release build reads `keystore.properties` at the repository root (git-ignored, holding `storeFile`, `storePassword`, `keyAlias` and `keyPassword`); without it, `assembleRelease` produces an unsigned APK.

## Project Layout

```
app/src/main/java/com/lumifold/wallpaper/
  model/     WallpaperItem, OpeningEffect, WallpaperRepository (catalog and preferences)
  privacy/   PrivacyPolicy, PrivacyTiltPolicy, PrivacyState, PrivacyFaceMapper, PrivacyCameraService,
             PrivacyController, PrivacyScopeRule, PrivacyShade, PrivacyCalibration (Virtual Privacy Screen)
  render/    FoldShaders (AGSL), FoldOptics (geometry spec), BlurPyramid, WallpaperShader, VideoFrames, ShaderSnapshots
  service/   FoldWallpaperService, FoldMotion (hold, finish and per-panel ranges), HingeTracker, CoverAwakeKeeper,
             FoldAccessibilityService and FoldGlass (effect over apps)
  ui/        MainActivity, LumifoldScreen, WallpaperDetailScreen, FoldPreviewView (3D preview), theme/
```

- Architecture details: [docs/handbooks/architecture.md](docs/handbooks/architecture.md)
- Known limits of this release: [docs/releases/v0/v0.6/development/v0.6.0-known-gaps.md](docs/releases/v0/v0.6/development/v0.6.0-known-gaps.md)
- Photo sources and licenses: [docs/reference/photo-credits.md](docs/reference/photo-credits.md)
