package com.lumifold.wallpaper.privacy

import kotlin.math.max

/** Thermal throttling profile for camera frame analysis. */
data class ThermalProfile(
    val minAnalyzeIntervalMs: Long,
    val pauseForThermal: Boolean
)

/** Pure mapping helpers turning ML Kit face boxes and display rotations into [PrivacyPolicy] inputs. */
object PrivacyFaceMapper {
    /** Upright image dimensions after applying [rotationDegrees] (0, 90, 180, or 270). */
    fun uprightSize(imageWidth: Int, imageHeight: Int, rotationDegrees: Int): Pair<Int, Int> {
        val normalized = ((rotationDegrees % 360) + 360) % 360
        return if (normalized == 90 || normalized == 270) {
            imageHeight to imageWidth
        } else {
            imageWidth to imageHeight
        }
    }

    /**
     * Converts a face bounding box in upright ML Kit coordinates to a normalized [PrivacyFace].
     * Returns null when image dimensions or box dimensions are non-positive.
     */
    fun toPrivacyFace(
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        uprightWidth: Int,
        uprightHeight: Int,
        yawDeg: Float,
        pitchDeg: Float,
        trackingId: Int?
    ): PrivacyFace? {
        if (uprightWidth <= 0 || uprightHeight <= 0) return null
        val boxW = max(0, right - left)
        val boxH = max(0, bottom - top)
        if (boxW <= 0 || boxH <= 0) return null
        val cx = ((left + right) * 0.5f / uprightWidth).coerceIn(0f, 1f)
        val cy = ((top + bottom) * 0.5f / uprightHeight).coerceIn(0f, 1f)
        val area = (boxW.toFloat() * boxH.toFloat()) / (uprightWidth.toFloat() * uprightHeight.toFloat())
        return PrivacyFace(
            centerX = cx,
            centerY = cy,
            area = area.coerceIn(0f, 1f),
            yawDeg = yawDeg,
            pitchDeg = pitchDeg,
            trackingId = trackingId
        )
    }

    /**
     * Maps Android [android.os.PowerManager] thermal status constants (0=NONE, 1=LIGHT, 2=MODERATE,
     * 3=SEVERE, 4+=CRITICAL/EMERGENCY/SHUTDOWN) to a software frame-rate gate.
     * Both Pixel 11 Pro Fold front cameras expose [15, 15] as their lowest hardware AE range, so
     * moderate thermal throttling drops to ~8 fps by gating analysis every 125 ms.
     */
    fun thermalProfile(thermalStatus: Int): ThermalProfile = when {
        thermalStatus >= 3 -> ThermalProfile(minAnalyzeIntervalMs = Long.MAX_VALUE, pauseForThermal = true)
        thermalStatus >= 2 -> ThermalProfile(minAnalyzeIntervalMs = 125L, pauseForThermal = false)
        else -> ThermalProfile(minAnalyzeIntervalMs = 0L, pauseForThermal = false)
    }

    /** Backoff sequence (ms) for retrying camera bind after contention or error: 1 s, 2 s, 4 s, then 10 s. */
    fun retryBackoffMs(attempt: Int): Long = when {
        attempt <= 0 -> 1000L
        attempt == 1 -> 2000L
        attempt == 2 -> 4000L
        else -> 10_000L
    }
}
