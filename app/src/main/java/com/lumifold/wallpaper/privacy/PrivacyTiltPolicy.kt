package com.lumifold.wallpaper.privacy

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * Pure Kotlin screen-inclination privacy policy for zero-camera Tilt mode.
 *
 * Uses unit quaternions from Android's `TYPE_GAME_ROTATION_VECTOR` (fused gyroscope + accelerometer)
 * to extract the inclination angle between the screen normal (`+Z_device`) and world-up (`+Z_world`).
 * By Euler's ZYZ decomposition, this inclination is strictly invariant to both:
 * 1. World-vertical yaw (turning your chair or body left/right while holding the phone steady).
 * 2. In-plane screen Z-axis spin (rotating the phone from portrait to landscape while facing you).
 *
 * Every screen tap re-anchors the current posture (`0 deg`, full brightness).
 */
class PrivacyTiltPolicy(
    private var clearAngleDeg: Float = DEFAULT_CLEAR_ANGLE_DEG,
    private var fullDimAngleDeg: Float = DEFAULT_FULL_DIM_ANGLE_DEG
) {
    private var anchorInclinationDeg: Float = Float.NaN
    private var latestInclinationDeg: Float = Float.NaN

    fun updateAngles(clearDeg: Float, fullDeg: Float) {
        clearAngleDeg = clearDeg.coerceIn(8f, 45f)
        fullDimAngleDeg = fullDeg.coerceAtLeast(clearAngleDeg + 15f)
    }

    /** Re-anchors the reading posture to the latest known orientation (called on screen tap / unlock). */
    fun reanchor(): Float {
        anchorInclinationDeg = latestInclinationDeg
        return 0f
    }

    fun reset() {
        anchorInclinationDeg = Float.NaN
        latestInclinationDeg = Float.NaN
    }

    /**
     * Feeds a raw rotation vector `[x, y, z]` or `[x, y, z, w]` from `SensorEvent.values` and
     * returns the target dim level in `0f..0.96f`.
     */
    fun onRotationVector(values: FloatArray): Float {
        val q = normalizeQuaternion(values) ?: return 0f
        val inclination = screenInclinationDeg(q)
        latestInclinationDeg = inclination
        if (anchorInclinationDeg.isNaN()) {
            anchorInclinationDeg = inclination
            return 0f
        }
        val angleDeg = abs(inclination - anchorInclinationDeg)
        return PrivacyPolicy.smoothAngleDim(angleDeg, clearAngleDeg, fullDimAngleDeg)
            .coerceAtMost(MAX_TILT_DIM)
    }

    companion object {
        const val DEFAULT_CLEAR_ANGLE_DEG = 22f
        const val DEFAULT_FULL_DIM_ANGLE_DEG = 55f
        const val MAX_TILT_DIM = 0.96f

        /** Normalizes a 3- or 4-element Android rotation vector into a unit quaternion `[x, y, z, w]`. */
        fun normalizeQuaternion(values: FloatArray): FloatArray? {
            if (values.size < 3) return null
            val x = values[0]
            val y = values[1]
            val z = values[2]
            if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return null
            val w = if (values.size >= 4 && values[3].isFinite()) {
                values[3]
            } else {
                val sq = 1f - (x * x + y * y + z * z)
                if (sq > 0f) sqrt(sq) else 0f
            }
            val norm = sqrt(x * x + y * y + z * z + w * w)
            if (!norm.isFinite() || norm <= 1e-6f) return null
            return floatArrayOf(x / norm, y / norm, z / norm, w / norm)
        }

        /**
         * Returns the angle in degrees (`0..180`) between the screen normal (`+Z_device`) and
         * world-up (`+Z_world`). Invariant to both world-vertical yaw and in-plane Z-axis spin
         * (portrait <-> landscape).
         */
        fun screenInclinationDeg(q: FloatArray): Float {
            val x = q[0]
            val y = q[1]
            val uz = (1f - 2f * (x * x + y * y)).coerceIn(-1f, 1f)
            return (acos(uz.toDouble()) * (180.0 / PI)).toFloat()
        }
    }
}
