package com.lumifold.wallpaper.privacy

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class PrivacyTiltPolicyTest {
    private fun quatForYawDeg(deg: Float): FloatArray {
        val rad = deg * PI / 180.0
        return floatArrayOf(0f, 0f, sin(rad / 2.0).toFloat(), cos(rad / 2.0).toFloat())
    }

    @Test fun staysClearWithinDeadzoneAndDimsGraduallyAsTiltIncreases() {
        val tilt = PrivacyTiltPolicy(clearAngleDeg = 22f, fullDimAngleDeg = 55f)
        // First sample anchors at 0 deg.
        assertEquals(0f, tilt.onRotationVector(quatForYawDeg(0f)), 1e-4f)
        // Within deadzone (15 deg): stays crystal clear.
        assertEquals(0f, tilt.onRotationVector(quatForYawDeg(15f)), 1e-4f)
        // Mid-angle (38.5 deg): progressive partial dim.
        val mid = tilt.onRotationVector(quatForYawDeg(38.5f))
        assertTrue("expected partial dim in 0.25..0.75, got $mid", mid in 0.25f..0.75f)
        // Steep angle (60 deg): near-black capped at MAX_TILT_DIM.
        assertEquals(PrivacyTiltPolicy.MAX_TILT_DIM, tilt.onRotationVector(quatForYawDeg(60f)), 1e-4f)
        // Tilting back to 5 deg restores clear immediately.
        assertEquals(0f, tilt.onRotationVector(quatForYawDeg(5f)), 1e-4f)
    }

    @Test fun reanchorOnTapRestoresFullBrightnessAtNewPosture() {
        val tilt = PrivacyTiltPolicy(clearAngleDeg = 22f, fullDimAngleDeg = 55f)
        tilt.onRotationVector(quatForYawDeg(0f))
        assertTrue(tilt.onRotationVector(quatForYawDeg(50f)) > 0.7f)

        // User taps the screen at the 50-degree posture -> becomes the new 0-degree reference.
        assertEquals(0f, tilt.reanchor(), 0f)
        assertEquals(0f, tilt.onRotationVector(quatForYawDeg(50f)), 1e-4f)
        assertEquals(0f, tilt.onRotationVector(quatForYawDeg(65f)), 1e-4f)
        assertTrue(tilt.onRotationVector(quatForYawDeg(100f)) > 0.7f)
    }

    @Test fun invalidOrShortVectorsFailOpen() {
        val tilt = PrivacyTiltPolicy()
        assertEquals(0f, tilt.onRotationVector(floatArrayOf(1f, 2f)), 0f)
        assertEquals(0f, tilt.onRotationVector(floatArrayOf(Float.NaN, 0f, 0f, 1f)), 0f)
    }
}
