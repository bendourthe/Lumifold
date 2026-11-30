package com.lumifold.wallpaper.privacy

import kotlin.math.abs

/** Outcome of a 2-second per-panel facing calibration capture. */
sealed class CalibrationResult {
    data class Success(val panel: PrivacyPanel, val yawDeg: Float, val pitchDeg: Float) : CalibrationResult()
    data class Rejected(val message: String) : CalibrationResult()
}

/**
 * Accumulates [FaceSummary] samples over [DURATION_MS] while the user looks naturally at the center
 * of the lit panel, then computes the averaged cone center or rejects noisy/multi-face captures.
 */
class PrivacyCalibration(val panel: PrivacyPanel) {
    private val yawSamples = mutableListOf<Float>()
    private val pitchSamples = mutableListOf<Float>()
    private var sawInvalidFaceCount = false

    fun addSample(summary: FaceSummary) {
        if (summary.panel != panel) return
        if (summary.count != 1 || !summary.ownerYawDeg.isFinite() || !summary.ownerPitchDeg.isFinite()) {
            sawInvalidFaceCount = true
            return
        }
        yawSamples.add(summary.ownerYawDeg)
        pitchSamples.add(summary.ownerPitchDeg)
    }

    fun finish(): CalibrationResult {
        if (sawInvalidFaceCount || yawSamples.size < MIN_SAMPLES) {
            return CalibrationResult.Rejected(MSG_NEED_SINGLE_FACE)
        }
        val avgYaw = yawSamples.sum() / yawSamples.size
        val avgPitch = pitchSamples.sum() / pitchSamples.size
        if (!avgYaw.isFinite() || !avgPitch.isFinite() ||
            abs(avgYaw) > MAX_PLAUSIBLE_DEG || abs(avgPitch) > MAX_PLAUSIBLE_DEG
        ) {
            return CalibrationResult.Rejected(MSG_IMPLAUSIBLE_ANGLE)
        }
        return CalibrationResult.Success(panel, avgYaw, avgPitch)
    }

    companion object {
        const val DURATION_MS = 2000L
        const val MIN_SAMPLES = 5
        const val MAX_PLAUSIBLE_DEG = 35f
        const val MSG_NEED_SINGLE_FACE = "Hold the phone as you normally read it, alone in view"
        const val MSG_IMPLAUSIBLE_ANGLE = "Look straight at the center of the screen and try again"
    }
}
