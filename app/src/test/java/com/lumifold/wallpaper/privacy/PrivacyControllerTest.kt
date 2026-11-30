package com.lumifold.wallpaper.privacy

import org.junit.Assert.assertEquals
import org.junit.Test

class PrivacyControllerTest {
    @Test fun offWhenDisabledAndNotRunning() {
        assertEquals(
            PrivacyStatusMessage.OFF,
            PrivacyController.evaluateStatus(
                enabledPref = false,
                hasCameraPermission = true,
                isAccessibilityEnabled = true,
                isServiceRunning = false,
                pausedReason = null
            )
        )
    }

    @Test fun stoppedTapToResumeAfterRebootOrProcessDeath() {
        assertEquals(
            PrivacyStatusMessage.STOPPED_TAP_TO_RESUME,
            PrivacyController.evaluateStatus(
                enabledPref = true,
                hasCameraPermission = true,
                isAccessibilityEnabled = true,
                isServiceRunning = false,
                pausedReason = null
            )
        )
    }

    @Test fun missingPermissionsTakePrecedenceWhenEnabled() {
        assertEquals(
            PrivacyStatusMessage.NEEDS_CAMERA_PERMISSION,
            PrivacyController.evaluateStatus(
                enabledPref = true,
                hasCameraPermission = false,
                isAccessibilityEnabled = true,
                isServiceRunning = false,
                pausedReason = null
            )
        )
        assertEquals(
            PrivacyStatusMessage.NEEDS_ACCESSIBILITY_SERVICE,
            PrivacyController.evaluateStatus(
                enabledPref = true,
                hasCameraPermission = true,
                isAccessibilityEnabled = false,
                isServiceRunning = false,
                pausedReason = null
            )
        )
    }

    @Test fun backgroundStartDeniedSurfacesOpenAppMessage() {
        assertEquals(
            PrivacyStatusMessage.OPEN_APP_TO_START,
            PrivacyController.evaluateStatus(
                enabledPref = true,
                hasCameraPermission = true,
                isAccessibilityEnabled = true,
                isServiceRunning = false,
                pausedReason = null,
                backgroundStartDenied = true
            )
        )
    }

    @Test fun runningAndPausedReasonsMapCleanly() {
        assertEquals(
            PrivacyStatusMessage.RUNNING,
            PrivacyController.evaluateStatus(true, true, true, true, null)
        )
        assertEquals(
            PrivacyStatusMessage.PAUSED_USER,
            PrivacyController.evaluateStatus(true, true, true, true, PauseReason.UserPaused)
        )
        assertEquals(
            PrivacyStatusMessage.PAUSED_CAMERA_IN_USE,
            PrivacyController.evaluateStatus(true, true, true, true, PauseReason.CameraInUse)
        )
        assertEquals(
            PrivacyStatusMessage.PAUSED_THERMAL,
            PrivacyController.evaluateStatus(true, true, true, true, PauseReason.Thermal)
        )
        assertEquals(
            PrivacyStatusMessage.PAUSED_NO_OVERLAY,
            PrivacyController.evaluateStatus(true, true, true, true, PauseReason.NoOverlay)
        )
    }
}
