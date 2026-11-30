package com.lumifold.wallpaper.privacy

import org.junit.Assert.*
import org.junit.Test

class PrivacyCalibrationTest {
    private fun sample(
        yaw: Float,
        pitch: Float,
        count: Int = 1,
        panel: PrivacyPanel = PrivacyPanel.INNER
    ) = FaceSummary(count = count, ownerYawDeg = yaw, ownerPitchDeg = pitch, panel = panel, timestampMs = 100L)

    @Test fun averagesValidSingleFaceSamples() {
        val cal = PrivacyCalibration(PrivacyPanel.INNER)
        val samples = listOf(2f to -4f, 4f to -6f, 6f to -2f, 4f to -4f, 4f to -4f)
        samples.forEach { (y, p) -> cal.addSample(sample(y, p)) }
        val result = cal.finish()
        assertTrue(result is CalibrationResult.Success)
        val ok = result as CalibrationResult.Success
        assertEquals(PrivacyPanel.INNER, ok.panel)
        assertEquals(4f, ok.yawDeg, 1e-4f)
        assertEquals(-4f, ok.pitchDeg, 1e-4f)
    }

    @Test fun rejectsWhenZeroOrMultipleFacesAppear() {
        val noFace = PrivacyCalibration(PrivacyPanel.COVER)
        repeat(6) { noFace.addSample(sample(0f, 0f, panel = PrivacyPanel.COVER)) }
        noFace.addSample(sample(Float.NaN, Float.NaN, count = 0, panel = PrivacyPanel.COVER))
        assertEquals(CalibrationResult.Rejected(PrivacyCalibration.MSG_NEED_SINGLE_FACE), noFace.finish())

        val twoFaces = PrivacyCalibration(PrivacyPanel.COVER)
        repeat(6) { twoFaces.addSample(sample(0f, 0f, panel = PrivacyPanel.COVER)) }
        twoFaces.addSample(sample(0f, 0f, count = 2, panel = PrivacyPanel.COVER))
        assertEquals(CalibrationResult.Rejected(PrivacyCalibration.MSG_NEED_SINGLE_FACE), twoFaces.finish())
    }

    @Test fun rejectsTooFewSamples() {
        val cal = PrivacyCalibration(PrivacyPanel.INNER)
        repeat(PrivacyCalibration.MIN_SAMPLES - 1) { cal.addSample(sample(0f, 0f)) }
        assertEquals(CalibrationResult.Rejected(PrivacyCalibration.MSG_NEED_SINGLE_FACE), cal.finish())
    }

    @Test fun rejectsImplausibleAnglesBeyond35Degrees() {
        val steepYaw = PrivacyCalibration(PrivacyPanel.INNER)
        repeat(6) { steepYaw.addSample(sample(36f, 0f)) }
        assertEquals(CalibrationResult.Rejected(PrivacyCalibration.MSG_IMPLAUSIBLE_ANGLE), steepYaw.finish())

        val steepPitch = PrivacyCalibration(PrivacyPanel.COVER)
        repeat(6) { steepPitch.addSample(sample(0f, -40f, panel = PrivacyPanel.COVER)) }
        assertEquals(CalibrationResult.Rejected(PrivacyCalibration.MSG_IMPLAUSIBLE_ANGLE), steepPitch.finish())
    }
}
