# Rear Display Crash Report

Paste-ready text for the Android Issue Tracker (component Framework). Attach `2026-11-10-system-server-crash.txt` from this folder.

## Title

```text
Pixel 11 Pro Fold: system_server crash (soft reboot) entering Rear Camera Selfie - SECONDARY_HOME started on rear display (state 5)
```

## Description

```text
SUMMARY
On a Pixel 11 Pro Fold, switching Pixel Camera to Rear Camera Selfie and unfolding the phone crashes system_server every time. The phone soft-reboots. The crash is a SecurityException thrown inside RootWindowContainer.onDisplayAdded when the framework starts SECONDARY_HOME on the display that just became the rear display.

DEVICE AND BUILD
- Device: Pixel 11 Pro Fold (yogi), stock, locked bootloader, not rooted
- Current build: google/yogi/yogi:17/CP4A.261105.040.D1/16731845:user/release-keys (security patch 2026-11-05)
- Also reproduced on: CD1A.261005.003 (October 2026)
- Launcher: Pixel Launcher (com.google.android.apps.nexuslauncher)

STEPS TO REPRODUCE
1. Open Pixel Camera with the phone folded.
2. Switch to the selfie camera.
3. Tap the Rear Camera Selfie control. The camera asks to unfold the phone.
4. Unfold the phone.

EXPECTED
The viewfinder moves to the cover screen and the rear camera is used.

ACTUAL
system_server crashes at once and the device soft-reboots. Reproduces 100% of the time (crash records on 2026-10-31, 2026-11-01, 2026-11-08, 2026-11-10).

CRASH
java.lang.SecurityException: Permission Denial: starting Intent { act=android.intent.action.MAIN cat=[android.intent.category.SECONDARY_HOME] flg=0x10000100 pkg=com.google.android.apps.nexuslauncher cmp=com.google.android.apps.nexuslauncher/com.android.launcher3.secondarydisplay.SecondaryDisplayLauncher (has extras) } from null (pid=1737, uid=1000) with launchTaskDisplayArea=DefaultTaskDisplayArea@114513127
  at com.android.server.wm.SafeActivityOptions.checkPermissions(SafeActivityOptions.java:303)
  at com.android.server.wm.SafeActivityOptions.getOptions(SafeActivityOptions.java:179)
  at com.android.server.wm.ActivityStarter.executeRequest(ActivityStarter.java:1322)
  at com.android.server.wm.ActivityStarter.execute(ActivityStarter.java:945)
  at com.android.server.wm.ActivityStartController.startHomeActivity(ActivityStartController.java:205)
  at com.android.server.wm.RootWindowContainer.startHomeOnTaskDisplayArea(RootWindowContainer.java:1523)
  at com.android.server.wm.RootWindowContainer.startHomeOnDisplay(RootWindowContainer.java:1446)
  at com.android.server.wm.RootWindowContainer.startSystemDecorations(RootWindowContainer.java:2867)
  at com.android.server.wm.RootWindowContainer.onDisplayAdded(RootWindowContainer.java:2841)
(full record attached)

Log lines just before the crash (system_server):
  LogicalDisplayMapper: Requesting Transition to state: 5, from state=2
  LogicalDisplay: Set canHostTasks for display 6: true
  ActivityTaskManager: Launch on display check: activity launch is not allowed on rear display
  ActivityTaskManager: Permission Denial: starting Intent { ... SECONDARY_HOME ... SecondaryDisplayLauncher ... }
  AndroidRuntime: *** FATAL EXCEPTION IN SYSTEM PROCESS: android.ui

ANALYSIS (from android16-qpr2-release source; line numbers on the device build differ)
1. The device has this flag on, in the server-populated DeviceConfig namespace lse_desktop_experience:
   com.android.server.display.feature.flags.enable_display_content_mode_management=true
2. With the flag on, LocalDisplayAdapter sets DisplayDeviceInfo.FLAG_ALLOWS_CONTENT_MODE_SWITCH on both built-in panels ("dumpsys display" shows FLAG_ALLOWS_CONTENT_MODE_SWITCH on "Inner Display" and "Outer Display").
3. On the transition to device state 5 (REAR_DISPLAY_OUTER_DEFAULT) the inner panel is added as a non-default display. LogicalDisplay.validateCanHostTasksLocked returns true for a display at POSITION_REAR.
4. RootWindowContainer.onDisplayAdded calls DisplayContent.updateShouldShowSystemDecorations(). allowContentModeSwitch() is true and canHostTasks() is true, so shouldShowSystemDecors is set to true. This path has no Display.FLAG_REAR check. The older force-desktop path in DisplayContent.isSystemDecorationsSupported() does have one (rearDisplayDisableForceDesktopSystemDecorations).
5. startSystemDecorations() then calls startHomeOnDisplay(). The rear-display launch policy rejects it and SafeActivityOptions.checkPermissions throws SecurityException on the android.ui thread, which is not caught, so system_server dies.

SUGGESTED FIX
Exclude rear displays in DisplayContent.allowContentModeSwitch() / updateShouldShowSystemDecorations() (do not show system decorations when Display.FLAG_REAR is set), and do not let a failed secondary home start in onDisplayAdded crash system_server.

WHAT WAS RULED OUT
- Third-party apps: reproduces with the only custom live wallpaper / accessibility app force-stopped and its accessibility service disabled.
- Device overrides: no device_state override, no wm size/density override, no DeviceConfig local overrides, force_desktop_mode_on_external_displays=0, override_desktop_experience_features unset (also tested with 0, same crash).
- The flag cannot be turned off by the user: "device_config override" is refused ("must add flag to the allowlist").

RELATED
Same exception and stack in GrapheneOS os-issue-tracker #4010 (Pixel 9 Pro Fold in 2024, Pixel 10 Pro Fold on 2026-10-09), which points to a recurring class of bug on rear-display transitions.

WORKAROUND
None known, other than not using Rear Camera Selfie.

A full bug report (adb bugreport) is available on request through a restricted attachment.
```
