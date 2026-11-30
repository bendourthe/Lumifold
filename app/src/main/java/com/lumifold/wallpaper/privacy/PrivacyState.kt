package com.lumifold.wallpaper.privacy

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Why the privacy camera service is temporarily not gating the screen. */
enum class PauseReason {
    UserPaused,
    CameraInUse,
    Thermal,
    NoOverlay,
    ScreenOff
}

/** Lightweight face telemetry published for calibration and debug diagnostics (never images). */
data class FaceSummary(
    val count: Int = 0,
    val ownerYawDeg: Float = Float.NaN,
    val ownerPitchDeg: Float = Float.NaN,
    val panel: PrivacyPanel = PrivacyPanel.COVER,
    val timestampMs: Long = 0L
)

/** Snapshot published by [PrivacyCameraService] and observed by [com.lumifold.wallpaper.service.FoldAccessibilityService] and UI. */
data class PrivacySnapshot(
    val running: Boolean = false,
    val pausedReason: PauseReason? = null,
    val decision: PrivacyDecision = PrivacyDecision.Shown,
    val faceSummary: FaceSummary = FaceSummary(),
    val lastUpdatedMs: Long = 0L
)

/** In-process state bus shared between the camera service, accessibility shade, and settings UI. */
object PrivacyState {
    private val _snapshot = MutableStateFlow(PrivacySnapshot())
    val snapshot: StateFlow<PrivacySnapshot> = _snapshot.asStateFlow()

    val isRunning: Boolean get() = _snapshot.value.running

    fun update(snapshot: PrivacySnapshot) {
        _snapshot.value = snapshot
    }

    fun markPaused(reason: PauseReason, nowMs: Long) {
        val current = _snapshot.value
        _snapshot.value = current.copy(
            pausedReason = reason,
            decision = PrivacyDecision.Shown,
            lastUpdatedMs = nowMs
        )
    }

    fun markStopped(nowMs: Long) {
        _snapshot.value = PrivacySnapshot(
            running = false,
            pausedReason = null,
            decision = PrivacyDecision.Shown,
            lastUpdatedMs = nowMs
        )
    }
}
