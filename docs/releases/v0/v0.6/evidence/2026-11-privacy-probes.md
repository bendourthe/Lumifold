# Pixel 11 Pro Fold Privacy Probes (T129)

- **Device**: Pixel 11 Pro Fold (`66301FDDJ003SU`)
- **Build**: `CP4A.261105.040.D1` (Android 17, SDK 37)
- **Date**: 2026-11-30
- **Constraints honored**: No root, no Shizuku, no device-state overrides, no display power or internal `display_settings.xml` mutations. `PrivacyCameraService` was stopped after each probe.

## 1. Front Camera IDs per Posture and Panel Switch

- **Command**: `adb -s 66301FDDJ003SU shell dumpsys media.camera`
- **Observed**:
  - `Number of camera devices: 2` (`Device 0 maps to "0"` BACK, physical IDs `[2, 4, 3]`; `Device 1 maps to "1"` FRONT, physical IDs `[6, 5]`).
  - Camera service event log shows Android HAL dynamically swapping physical sub-cameras behind logical device `"1"` on fold/unfold:
    - Closing to cover: `REMOVE device 1 : 6, reason: (Device status changed to 0)` and `ADD device 1 : 5, reason: (Device status changed to 1)`.
    - Opening to inner: `REMOVE device 1 : 5, reason: (Device status changed to 0)` and `ADD device 1 : 6, reason: (Device status changed to 1)`.
- **Design impact (Phase 2.2)**: CameraX `CameraSelector.DEFAULT_FRONT_CAMERA` (logical ID `"1"`) follows the active panel's selfie camera automatically without hardcoding physical IDs. `PrivacyCameraService` still rebinds on `DisplayManager` panel switch to keep `ImageAnalysis.targetRotation` and the active physical stream synchronized.
- **Unfold/fold survival & first-frame timing**: Pending live unfold/fold user test (tracked for Phase 3/5 hardware verification).

## 2. Camera Foreground Service Start Paths

- **Command**: Launched `MainActivity` with debug intent extra `privacy_action=start`, then checked `adb -s 66301FDDJ003SU shell dumpsys activity services com.lumifold.wallpaper/.privacy.PrivacyCameraService`.
- **Observed**:
  - `isForeground=true foregroundId=4101 types=0x00000040` (`FOREGROUND_SERVICE_TYPE_CAMERA`), `actions=2` (Pause/Resume and Stop), zero background-FGS errors in logcat.
  - Notification `Pause`, `Resume`, and `Stop` actions target the already-running foreground service cleanly.
  - Per Android 14+/17 documented FGS rules, `TileService.onClick` is not a camera FGS exemption, so the Quick Settings tile stops directly and starts by opening `MainActivity` via `startActivityAndCollapse(PendingIntent)`.
- **Design impact (Phase 2.3, Phase 4.3)**: `PrivacyController` starts only from a visible activity and surfaces `OPEN_APP_TO_START` on `ForegroundServiceStartNotAllowedException` / `SecurityException`.

## 3. Overlay Z-Order (`TYPE_ACCESSIBILITY_OVERLAY` vs `TYPE_APPLICATION_OVERLAY`)

- **Command**: `adb -s 66301FDDJ003SU shell dumpsys window windows`
- **Observed**:
  - `ty=ACCESSIBILITY_OVERLAY` (`type=2032`, `com.lumifold.wallpaper`): `mBaseLayer=311000`.
  - `ty=NAVIGATION_BAR_PANEL` (`type=2024`, `ScreenDecorOverlay`): `mBaseLayer=251000`.
  - `ty=NOTIFICATION_SHADE` (`type=2040`, includes lock screen / keyguard): `mBaseLayer=171000`.
  - `ty=STATUS_BAR` (`type=2000`): `mBaseLayer=151000`.
  - `InputMethod` (`type=2011`): `mBaseLayer=131000`.
  - `ty=APPLICATION_OVERLAY` (`type=2038`, `ShellDropTarget`): `mBaseLayer=111000`.
- **Design impact (Phase 3.1, Phase 3.2)**: `TYPE_ACCESSIBILITY_OVERLAY` covers status bar, navigation bar, IME, notification shade, and lock screen. `PrivacyShade` uses `TYPE_ACCESSIBILITY_OVERLAY` exclusively (no `TYPE_APPLICATION_OVERLAY` fallback) and explicitly hides while `KeyguardManager.isKeyguardLocked` is true (per the 2026-11-30 grill decision).

## 4. ML Kit Face Detection Latency, FPS, Euler Angles, and Battery

- **Configuration**: Bundled `com.google.mlkit:face-detection:16.1.7`, `PERFORMANCE_MODE_FAST`, `LANDMARK_MODE_NONE`, `CONTOUR_MODE_NONE`, `CLASSIFICATION_MODE_NONE`, `setMinFaceSize(0.05f)`, tracking enabled, `640x480` `ImageAnalysis` with `STRATEGY_KEEP_ONLY_LATEST` and Camera2 `CONTROL_AE_TARGET_FPS_RANGE = [15, 15]`.
- **Observed (`LumifoldPrivacy` logcat, 2026-11-30 14:50:55-14:51:07)**:
  - Steady-state FPS: `14.8`, `15.2`, `15.3`, `14.6` fps (target 15 fps met).
  - Average per-frame ML Kit latency: `23 ms` to `32 ms` (first warm-up frame `64 ms`).
  - Euler yaw and pitch ARE populated in FAST/NONE/NONE/NONE mode (e.g. `yaw=-25.60 pitch=2.08 area=0.088`, `yaw=-17.85 pitch=8.71 area=0.085`).
  - Hardware `aeAvailableTargetFpsRanges` on logical `"1"`, inner `"6"`, and cover `"5"`: `[15, 15], [24, 24], [15, 30], [24, 30], [30, 30], [15, 60], [60, 60]` (no 8 fps hardware range).
- **Design impact (Phase 2.2)**: Moderate thermal throttling (`PowerManager.THERMAL_STATUS_MODERATE`) uses a 125 ms software frame gate (~8 fps) while keeping hardware AE at `[15, 15]`.
- **15-minute screen-on battery drain (`dumpsys batterystats`)**: Deferred to Phase 5 end-to-end hardware testing against the <= 5%/hour go/no-go budget.

## 5. Camera Contention (Google Camera)

- **Command**: Launched `android.media.action.STILL_IMAGE_CAMERA` for 4 s while `PrivacyCameraService` ran, then pressed `KEYCODE_HOME`.
- **Observed (`LumifoldPrivacy` logcat, 2026-11-30 14:48:48-14:48:52)**:
  - `14:48:48.164 W LumifoldPrivacy: CameraState error code=2 type=OPENING` (`ERROR_CAMERA_IN_USE`).
  - `14:48:48.882-14:48:51.754 W LumifoldPrivacy: CameraState error code=1 type=OPENING` (`ERROR_MAX_CAMERAS_IN_USE`, ~700 ms intervals while Google Camera held the camera).
  - `14:48:52.601 D LumifoldPrivacy: CameraState OPEN panel=COVER` immediately after Google Camera closed, with the first analyzed frame delivered 144 ms later (`14:48:52.745`).
- **Design impact (Phase 2.2)**: `PrivacyCameraService` marks `Paused(CameraInUse)` (failing open per grill decision) on `CameraState.error`, lets CameraX retry automatically while `type == OPENING`, and only schedules manual backoff rebinds on `CLOSED` after `OPEN` or `PENDING_OPEN`.

## 6. Sensor Orientation and Target Rotation

- **Observed (`dumpsys media.camera` + `LumifoldPrivacy` logcat)**:
  - Logical `"1"`, inner physical `"6"`, and cover physical `"5"` all report `android.sensor.orientation = 270`.
  - With `ImageAnalysis.targetRotation = display.rotation` (`ROTATION_0`), CameraX delivers `imageInfo.rotationDegrees = 270` and upright `480x640` coordinates to ML Kit.
- **Inner portrait/landscape yaw-sign check**: Pending interactive unfold/rotate check (per-panel calibration absorbs any residual offset).

## 7. Screen-Off and Wake/Unlock Rebind

- **Command**: `KEYCODE_SLEEP` (3 s) -> `KEYCODE_WAKEUP` while `PrivacyCameraService` was running.
- **Observed (`LumifoldPrivacy` logcat, 2026-11-30 14:51:02-14:51:07)**:
  - `14:51:02.298 I LumifoldPrivacy: Camera closed (screenOff)`.
  - `14:51:04.840 I LumifoldPrivacy: Camera bound (android.intent.action.SCREEN_ON) panel=COVER rotation=0`.
  - `14:51:04.855 D LumifoldPrivacy: CameraState OPEN panel=COVER` (15 ms).
  - `14:51:04.992 D LumifoldPrivacy: Stats ... avgLatency=25ms` (first analyzed frame in 152 ms; steady `14.6 fps`).
- **Design impact (Phase 2.2, Phase 3.2)**: Camera unbinds cleanly on `ACTION_SCREEN_OFF` and rebinds with full camera access on `ACTION_SCREEN_ON`. `FoldAccessibilityService.onAccessibilityEvent` also calls `PrivacyCameraService.activeInstance?.notifyUnlockedWindowEvent()` as a fallback after face/fingerprint unlock.

## 8 & 9. Panel-Switch First-Frame Latency and Onlooker Angle Trials

- **Status**: Requires physical unfolding/folding and a second person at 0.5 m / 1 m (0, 30, 45, 60 degrees). Tracked for interactive verification once Phase 3 (`PrivacyShade`) and Phase 4 (UI + calibration) are wired so the full end-to-end experience can be exercised together.
