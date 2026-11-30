package com.lumifold.wallpaper.privacy

import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.lumifold.wallpaper.model.WallpaperRepository as Repo
import com.lumifold.wallpaper.service.FoldAccessibilityService

/** User-visible status derived from preference, mode, permissions, and live service state. */
enum class PrivacyStatusMessage {
    OFF,
    RUNNING_TILT,
    RUNNING,
    PAUSED_USER,
    PAUSED_CAMERA_IN_USE,
    PAUSED_THERMAL,
    PAUSED_NO_OVERLAY,
    STOPPED_TAP_TO_RESUME,
    NEEDS_CAMERA_PERMISSION,
    NEEDS_ACCESSIBILITY_SERVICE,
    OPEN_APP_TO_START
}

/** Result of a [PrivacyController.start] call. */
sealed class PrivacyStartResult {
    data object Started : PrivacyStartResult()
    data class Refused(val reason: PrivacyStatusMessage) : PrivacyStartResult()
}

/**
 * Serializes start and stop requests for Virtual Privacy Screen across both [PrivacyMode.TILT]
 * (zero camera, driven by [FoldAccessibilityService]) and [PrivacyMode.CAMERA] (foreground service).
 */
object PrivacyController {
    private const val TAG = "LumifoldPrivacy"

    @Volatile
    private var lastStartFailure: String? = null

    internal fun recordStartFailure(reason: String) {
        lastStartFailure = reason
    }

    internal fun clearStartFailure() {
        lastStartFailure = null
    }

    /** Pure status computation unit-tested across all mode/preference/permission/service combinations. */
    fun evaluateStatus(
        enabledPref: Boolean,
        hasCameraPermission: Boolean,
        isAccessibilityEnabled: Boolean,
        isServiceRunning: Boolean,
        pausedReason: PauseReason?,
        backgroundStartDenied: Boolean = false,
        mode: PrivacyMode = PrivacyMode.CAMERA
    ): PrivacyStatusMessage = when {
        mode == PrivacyMode.TILT -> when {
            !enabledPref -> PrivacyStatusMessage.OFF
            !isAccessibilityEnabled -> PrivacyStatusMessage.NEEDS_ACCESSIBILITY_SERVICE
            else -> PrivacyStatusMessage.RUNNING_TILT
        }
        backgroundStartDenied -> PrivacyStatusMessage.OPEN_APP_TO_START
        !enabledPref && !isServiceRunning -> PrivacyStatusMessage.OFF
        !hasCameraPermission -> PrivacyStatusMessage.NEEDS_CAMERA_PERMISSION
        !isAccessibilityEnabled -> PrivacyStatusMessage.NEEDS_ACCESSIBILITY_SERVICE
        !isServiceRunning -> PrivacyStatusMessage.STOPPED_TAP_TO_RESUME
        pausedReason == PauseReason.UserPaused -> PrivacyStatusMessage.PAUSED_USER
        pausedReason == PauseReason.CameraInUse -> PrivacyStatusMessage.PAUSED_CAMERA_IN_USE
        pausedReason == PauseReason.Thermal -> PrivacyStatusMessage.PAUSED_THERMAL
        pausedReason == PauseReason.NoOverlay -> PrivacyStatusMessage.PAUSED_NO_OVERLAY
        else -> PrivacyStatusMessage.RUNNING
    }

    fun isActive(context: Context): Boolean {
        val mode = Repo.getPrivacyMode(context)
        return when (mode) {
            PrivacyMode.TILT -> Repo.isPrivacyEnabled(context) && FoldAccessibilityService.isOverlayAvailable
            PrivacyMode.CAMERA -> PrivacyState.isRunning
        }
    }

    fun currentStatus(context: Context): PrivacyStatusMessage {
        val mode = Repo.getPrivacyMode(context)
        val snap = PrivacyState.snapshot.value
        val hasCamera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        return evaluateStatus(
            enabledPref = Repo.isPrivacyEnabled(context),
            hasCameraPermission = hasCamera,
            isAccessibilityEnabled = FoldAccessibilityService.isOverlayAvailable,
            isServiceRunning = snap.running,
            pausedReason = snap.pausedReason,
            backgroundStartDenied = lastStartFailure == "background_start_denied",
            mode = mode
        )
    }

    @Synchronized
    fun start(context: Context, mode: PrivacyMode = Repo.getPrivacyMode(context)): PrivacyStartResult {
        if (!FoldAccessibilityService.isOverlayAvailable) {
            return PrivacyStartResult.Refused(PrivacyStatusMessage.NEEDS_ACCESSIBILITY_SERVICE)
        }
        Repo.setPrivacyMode(context, mode)
        if (mode == PrivacyMode.TILT) {
            stopCameraServiceOnly(context)
            Repo.setPrivacyEnabled(context, true)
            clearStartFailure()
            return PrivacyStartResult.Started
        }
        val hasCamera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (!hasCamera) {
            return PrivacyStartResult.Refused(PrivacyStatusMessage.NEEDS_CAMERA_PERMISSION)
        }
        Repo.setPrivacyEnabled(context, true)
        clearStartFailure()
        val intent = Intent(context, PrivacyCameraService::class.java).setAction(PrivacyCameraService.ACTION_START)
        return try {
            ContextCompat.startForegroundService(context, intent)
            PrivacyStartResult.Started
        } catch (e: ForegroundServiceStartNotAllowedException) {
            Log.w(TAG, "Cannot start PrivacyCameraService from background: ${e.message}")
            recordStartFailure("background_start_denied")
            PrivacyStartResult.Refused(PrivacyStatusMessage.OPEN_APP_TO_START)
        } catch (e: SecurityException) {
            Log.w(TAG, "SecurityException starting PrivacyCameraService: ${e.message}")
            recordStartFailure("background_start_denied")
            PrivacyStartResult.Refused(PrivacyStatusMessage.OPEN_APP_TO_START)
        }
    }

    @Synchronized
    fun stop(context: Context) {
        Repo.setPrivacyEnabled(context, false)
        clearStartFailure()
        stopCameraServiceOnly(context)
    }

    private fun stopCameraServiceOnly(context: Context) {
        val intent = Intent(context, PrivacyCameraService::class.java).setAction(PrivacyCameraService.ACTION_STOP)
        runCatching { context.stopService(intent) }
    }
}
