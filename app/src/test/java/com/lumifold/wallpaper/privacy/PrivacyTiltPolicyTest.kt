package com.lumifold.wallpaper.privacy

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class PrivacyTiltPolicyTest {
    private fun quatAxisAngle(ax: Float, ay: Float, az: Float, deg: Float): FloatArray {
        val rad = deg * PI / 180.0
        val s = sin(rad / 2.0).toFloat()
        val c = cos(rad / 2.0).toFloat()
        return floatArrayOf(ax * s, ay * s, az * s, c)
    }

    private fun quatMul(a: FloatArray, b: FloatArray): FloatArray = floatArrayOf(
        a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1],
        a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0],
        a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3],
        a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2]
    )

    private fun quatForPitchDeg(deg: Float): FloatArray = quatAxisAngle(1f, 0f, 0f, deg)
    private fun quatForRollDeg(deg: Float): FloatArray = quatAxisAngle(0f, 1f, 0f, deg)
    private fun quatForWorldYawDeg(deg: Float): FloatArray = quatAxisAngle(0f, 0f, 1f, deg)

    @Test fun staysClearWithinDeadzoneAndDimsGraduallyAsTiltIncreases() {
        val tilt = PrivacyTiltPolicy(clearAngleDeg = 22f, fullDimAngleDeg = 55f)
        // First sample anchors at 0 deg roll.
        assertEquals(0f, tilt.onRotationVector(quatForRollDeg(0f)), 1e-4f)
        // Within deadzone (15 deg): stays crystal clear.
        assertEquals(0f, tilt.onRotationVector(quatForRollDeg(15f)), 1e-4f)
        // Mid-angle (38.5 deg): progressive partial dim.
        val mid = tilt.onRotationVector(quatForRollDeg(38.5f))
        assertTrue("expected partial dim in 0.25..0.75, got $mid", mid in 0.25f..0.75f)
        // Steep angle (60 deg): near-black capped at MAX_TILT_DIM.
        assertEquals(PrivacyTiltPolicy.MAX_TILT_DIM, tilt.onRotationVector(quatForRollDeg(60f)), 1e-4f)
        // Tilting back to 5 deg restores clear immediately.
        assertEquals(0f, tilt.onRotationVector(quatForRollDeg(5f)), 1e-4f)
    }

    @Test fun rotatingUserBodyAroundWorldVerticalNeverDims() {
        val tilt = PrivacyTiltPolicy(clearAngleDeg = 18f, fullDimAngleDeg = 45f)
        // User holds phone at a typical 45-degree handheld reading pitch.
        val handheld = quatForPitchDeg(45f)
        assertEquals(0f, tilt.onRotationVector(handheld), 1e-4f)
        // User rotates their body/chair left or right by 45, 90, 180 degrees around world vertical.
        for (yaw in listOf(-120f, -60f, 45f, 90f, 180f)) {
            val turned = quatMul(quatForWorldYawDeg(yaw), handheld)
            assertEquals("world yaw $yaw should not dim", 0f, tilt.onRotationVector(turned), 1e-4f)
        }
        // Tilting the phone itself (pitching another 40 deg forward) still dims normally.
        val tiltedPhone = quatMul(quatForWorldYawDeg(90f), quatForPitchDeg(85f))
        assertTrue("tilting phone after body turn should dim", tilt.onRotationVector(tiltedPhone) > 0.6f)
    }

    @Test fun rotatingPortraitToLandscapeAroundScreenZNeverDims() {
        val tilt = PrivacyTiltPolicy(clearAngleDeg = 18f, fullDimAngleDeg = 45f)
        // User holds phone at 45-degree handheld reading pitch in portrait.
        val portrait = quatForPitchDeg(45f)
        assertEquals(0f, tilt.onRotationVector(portrait), 1e-4f)
        // User rotates phone in-plane around screen +Z (portrait -> landscape -> upside-down).
        for (spinDeg in listOf(-90f, 45f, 90f, 180f)) {
            val spun = quatMul(portrait, quatAxisAngle(0f, 0f, 1f, spinDeg))
            assertEquals("in-plane Z spin $spinDeg should not dim", 0f, tilt.onRotationVector(spun), 1e-4f)
        }
        // Tilting the phone away after rotating to landscape still dims normally.
        val landscapeTilted = quatMul(quatForPitchDeg(85f), quatAxisAngle(0f, 0f, 1f, 90f))
        assertTrue("tilting phone in landscape should dim", tilt.onRotationVector(landscapeTilted) > 0.6f)
    }

    @Test fun reanchorOnTapRestoresFullBrightnessAtNewPosture() {
        val tilt = PrivacyTiltPolicy(clearAngleDeg = 22f, fullDimAngleDeg = 55f)
        tilt.onRotationVector(quatForPitchDeg(0f))
        assertTrue(tilt.onRotationVector(quatForPitchDeg(50f)) > 0.7f)

        // User taps the screen at the 50-degree posture -> becomes the new 0-degree reference.
        assertEquals(0f, tilt.reanchor(), 0f)
        assertEquals(0f, tilt.onRotationVector(quatForPitchDeg(50f)), 1e-4f)
        assertEquals(0f, tilt.onRotationVector(quatForPitchDeg(65f)), 1e-4f)
        assertTrue(tilt.onRotationVector(quatForPitchDeg(100f)) > 0.7f)
    }

    @Test fun invalidOrShortVectorsFailOpen() {
        val tilt = PrivacyTiltPolicy()
        assertEquals(0f, tilt.onRotationVector(floatArrayOf(1f, 2f)), 0f)
        assertEquals(0f, tilt.onRotationVector(floatArrayOf(Float.NaN, 0f, 0f, 1f)), 0f)
    }
}
