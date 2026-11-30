package com.lumifold.wallpaper.privacy

import org.junit.Assert.*
import org.junit.Test

class PrivacyFaceMapperTest {
    @Test fun uprightSizeSwapsWidthAndHeightAt90And270() {
        assertEquals(640 to 480, PrivacyFaceMapper.uprightSize(640, 480, 0))
        assertEquals(480 to 640, PrivacyFaceMapper.uprightSize(640, 480, 90))
        assertEquals(640 to 480, PrivacyFaceMapper.uprightSize(640, 480, 180))
        assertEquals(480 to 640, PrivacyFaceMapper.uprightSize(640, 480, 270))
        assertEquals(480 to 640, PrivacyFaceMapper.uprightSize(640, 480, -90))
    }

    @Test fun toPrivacyFaceNormalizesBoxCenterAndArea() {
        val face = PrivacyFaceMapper.toPrivacyFace(
            left = 120,
            top = 160,
            right = 360,
            bottom = 480,
            uprightWidth = 480,
            uprightHeight = 640,
            yawDeg = -5f,
            pitchDeg = 3f,
            trackingId = 7
        )
        assertNotNull(face)
        assertEquals(0.5f, face!!.centerX, 1e-4f)
        assertEquals(0.5f, face.centerY, 1e-4f)
        assertEquals(0.25f, face.area, 1e-4f)
        assertEquals(-5f, face.yawDeg, 0f)
        assertEquals(3f, face.pitchDeg, 0f)
        assertEquals(7, face.trackingId)
    }

    @Test fun toPrivacyFaceRejectsZeroOrNegativeDimensions() {
        assertNull(PrivacyFaceMapper.toPrivacyFace(10, 10, 10, 50, 480, 640, 0f, 0f, 1))
        assertNull(PrivacyFaceMapper.toPrivacyFace(10, 50, 50, 10, 480, 640, 0f, 0f, 1))
        assertNull(PrivacyFaceMapper.toPrivacyFace(10, 10, 50, 50, 0, 640, 0f, 0f, 1))
    }

    @Test fun thermalProfileDropsTo8FpsAtModerateAndPausesAtSevere() {
        assertEquals(ThermalProfile(0L, false), PrivacyFaceMapper.thermalProfile(0))
        assertEquals(ThermalProfile(0L, false), PrivacyFaceMapper.thermalProfile(1))
        assertEquals(ThermalProfile(125L, false), PrivacyFaceMapper.thermalProfile(2))
        assertTrue(PrivacyFaceMapper.thermalProfile(3).pauseForThermal)
        assertTrue(PrivacyFaceMapper.thermalProfile(4).pauseForThermal)
    }

    @Test fun retryBackoffFollows1s2s4s10sSequence() {
        assertEquals(1000L, PrivacyFaceMapper.retryBackoffMs(0))
        assertEquals(2000L, PrivacyFaceMapper.retryBackoffMs(1))
        assertEquals(4000L, PrivacyFaceMapper.retryBackoffMs(2))
        assertEquals(10_000L, PrivacyFaceMapper.retryBackoffMs(3))
        assertEquals(10_000L, PrivacyFaceMapper.retryBackoffMs(10))
    }
}
