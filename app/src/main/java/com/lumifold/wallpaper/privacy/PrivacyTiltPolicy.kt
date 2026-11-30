package com.lumifold.wallpaper.privacy

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * Pure Kotlin 3D-rotation privacy policy for zero-camera Tilt mode.
 *
 * Uses unit quaternions from Android's `TYPE_GAME_ROTATION_VECTOR` (fused gyroscope + accelerometer,
 * tracking pitch, roll, and horizontal yaw with negligible battery impact). Every screen tap
 * re-anchors the current phone orientation as the user's reading posture (`0 deg`, full brightness).
 * As the phone tilts or turns away beyond [clearAngleDeg], the screen dims smoothly toward black
 * like a physical privacy film; tilting back or tapping anywhere restores full brightness.
 */
class PrivacyTiltPolicy(
    private var clearAngleDeg: Float = DEFAULT_CLEAR_ANGLE_DEG,
    private var fullDimAngleDeg: Float = DEFAULT_FULL_DIM_ANGLE_DEG
) {
    private var anchor: FloatArray? = null
    private var latest: FloatArray? = null

    fun updateAngles(clearDeg: Float, fullDeg: Float) {
        clearAngleDeg = clearDeg.coerceIn(10f, 45f)
        fullDimAngleDeg = fullDeg.coerceAtLeast(clearAngleDeg + 15f)
    }

    /** Re-anchors the reading posture to the latest known orientation (called on screen tap / unlock). */
    fun reanchor(): Float {
        anchor = latest?.copyOf()
        return 0f
    }

    fun reset() {
        anchor = null
        latest = null
    }

    /**
     * Feeds a raw rotation vector `[x, y, z]` or `[x, y, z, w]` from `SensorEvent.values` and
     * returns the target dim level in `0f..0.96f`.
     */
    fun onRotationVector(values: FloatArray): Float {
        val q = normalizeQuaternion(values) ?: return 0f
        latest = q
        val ref = anchor
        if (ref == null) {
            anchor = q.copyOf()
            return 0f
        }
        val angleDeg = geodesicAngleDeg(ref, q)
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

        /** Geodesic angle in degrees (`0..180`) between two unit quaternions. */
        fun geodesicAngleDeg(a: FloatArray, b: FloatArray): Float {
            val dot = abs(a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3]).coerceIn(0f, 1f)
            return (2.0 * acos(dot.toDouble()) * (180.0 / PI)).toFloat()
        }
    }
}
