package com.lumifold.wallpaper.privacy

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * Pure Kotlin screen-normal privacy policy for zero-camera Tilt mode.
 *
 * Uses unit quaternions from Android's `TYPE_GAME_ROTATION_VECTOR` (fused gyroscope + accelerometer)
 * to track the screen normal vector (`+Z_device`, pointing out of the screen toward the user) in
 * 3D space.
 * - Rotation around the phone's Z axis (portrait <-> landscape while facing the user) leaves the
 *   screen normal unchanged (`0 deg`, no dimming).
 * - Rotation around the phone's X or Y axes (tilting up/down or turning left/right in either
 *   portrait or landscape) moves the screen normal 1:1 and dims smoothly toward black.
 *
 * Every screen tap re-anchors the current posture (`0 deg`, full brightness).
 */
class PrivacyTiltPolicy(
    private var clearAngleDeg: Float = DEFAULT_CLEAR_ANGLE_DEG,
    private var fullDimAngleDeg: Float = DEFAULT_FULL_DIM_ANGLE_DEG
) {
    private var anchorNormal: FloatArray? = null
    private var latestNormal: FloatArray? = null

    fun updateAngles(clearDeg: Float, fullDeg: Float) {
        clearAngleDeg = clearDeg.coerceIn(8f, 45f)
        fullDimAngleDeg = fullDeg.coerceAtLeast(clearAngleDeg + 15f)
    }

    /** Re-anchors the reading posture to the latest known orientation (called on screen tap / unlock). */
    fun reanchor(): Float {
        anchorNormal = latestNormal?.copyOf()
        return 0f
    }

    fun reset() {
        anchorNormal = null
        latestNormal = null
    }

    /**
     * Feeds a raw rotation vector `[x, y, z]` or `[x, y, z, w]` from `SensorEvent.values` and
     * returns the target dim level in `0f..0.96f`.
     */
    fun onRotationVector(values: FloatArray): Float {
        val q = normalizeQuaternion(values) ?: return 0f
        val normal = screenNormalInWorldFrame(q)
        latestNormal = normal
        val ref = anchorNormal
        if (ref == null) {
            anchorNormal = normal.copyOf()
            return 0f
        }
        val angleDeg = vectorAngleDeg(ref, normal)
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
         * Returns the screen normal `+Z_device = (0, 0, 1)` rotated into world coordinates
         * (`R(q) * (0, 0, 1)`). Invariant to rotation around the phone's Z axis (portrait <->
         * landscape) while tracking rotation around the phone's X and Y axes 1:1.
         */
        fun screenNormalInWorldFrame(q: FloatArray): FloatArray {
            val x = q[0]
            val y = q[1]
            val z = q[2]
            val w = q[3]
            return floatArrayOf(
                2f * (x * z + w * y),
                2f * (y * z - w * x),
                1f - 2f * (x * x + y * y)
            )
        }

        /** Angle in degrees (`0..180`) between two unit 3D vectors. */
        fun vectorAngleDeg(a: FloatArray, b: FloatArray): Float {
            val dot = (a[0] * b[0] + a[1] * b[1] + a[2] * b[2]).coerceIn(-1f, 1f)
            return (acos(dot.toDouble()) * (180.0 / PI)).toFloat()
        }
    }
}
