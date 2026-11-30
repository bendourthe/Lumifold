package com.lumifold.wallpaper.privacy

import org.junit.Assert.*
import org.junit.Test

class PrivacyPolicyTest {
    private fun ownerFace(
        x: Float = 0.5f,
        y: Float = 0.5f,
        area: Float = 0.12f,
        yaw: Float = 0f,
        pitch: Float = 0f,
        id: Int? = 1
    ) = PrivacyFace(x, y, area, yaw, pitch, id)

    private fun showOwner(policy: PrivacyPolicy, startMs: Long = 0L, panel: PrivacyPanel = PrivacyPanel.INNER): Long {
        policy.evaluate(startMs, panel, listOf(ownerFace()))
        val shownAt = startMs + PrivacyConfig.SHOW_DELAY_MS
        assertEquals(PrivacyDecision.Shown, policy.evaluate(shownAt, panel, listOf(ownerFace())))
        return shownAt
    }

    @Test fun ownerFacingShowsAfterShowDelay() {
        val policy = PrivacyPolicy()
        assertEquals(PrivacyDecision.Hidden(HideReason.NoOwner), policy.currentDecision)
        assertTrue(policy.evaluate(0L, PrivacyPanel.INNER, listOf(ownerFace())) is PrivacyDecision.Hidden)
        assertTrue(policy.evaluate(100L, PrivacyPanel.INNER, listOf(ownerFace())) is PrivacyDecision.Hidden)
        assertEquals(PrivacyDecision.Shown, policy.evaluate(150L, PrivacyPanel.INNER, listOf(ownerFace())))
    }

    @Test fun ownerTurningAwayHidesAfterHideDelayAndRestoresWhenFacingAgain() {
        val policy = PrivacyPolicy()
        val t = showOwner(policy)

        val turned = ownerFace(yaw = 35f)
        assertEquals(PrivacyDecision.Shown, policy.evaluate(t + 50L, PrivacyPanel.INNER, listOf(turned)))
        assertEquals(PrivacyDecision.Shown, policy.evaluate(t + 200L, PrivacyPanel.INNER, listOf(turned)))
        assertEquals(
            PrivacyDecision.Hidden(HideReason.LookingAway),
            policy.evaluate(t + 250L, PrivacyPanel.INNER, listOf(turned))
        )

        // Looking back restores after SHOW_DELAY_MS.
        assertTrue(policy.evaluate(t + 300L, PrivacyPanel.INNER, listOf(ownerFace())) is PrivacyDecision.Hidden)
        assertEquals(PrivacyDecision.Shown, policy.evaluate(t + 450L, PrivacyPanel.INNER, listOf(ownerFace())))
    }

    @Test fun ownerLeavingHidesWithNoOwner() {
        val policy = PrivacyPolicy()
        val t = showOwner(policy)

        assertEquals(PrivacyDecision.Shown, policy.evaluate(t + 50L, PrivacyPanel.INNER, emptyList()))
        assertEquals(
            PrivacyDecision.Hidden(HideReason.NoOwner),
            policy.evaluate(t + 250L, PrivacyPanel.INNER, emptyList())
        )
    }

    @Test fun secondPersonStayingAfterOwnerLeavesDoesNotInheritOwnerRole() {
        val policy = PrivacyPolicy()
        val t = showOwner(policy)

        // Owner leaves; another person sits off to the left with a different size and ID.
        val bystander = PrivacyFace(centerX = 0.15f, centerY = 0.45f, area = 0.03f, yawDeg = 21f, pitchDeg = 0f, trackingId = 2)
        policy.evaluate(t + 50L, PrivacyPanel.INNER, listOf(bystander))
        assertEquals(
            PrivacyDecision.Hidden(HideReason.NoOwner),
            policy.evaluate(t + 250L, PrivacyPanel.INNER, listOf(bystander))
        )

        // Bystander stays in view and faces the screen for a full second: must remain hidden.
        for (dt in listOf(400L, 600L, 900L, 1400L)) {
            assertTrue(
                "bystander inherited owner role at $dt",
                policy.evaluate(t + dt, PrivacyPanel.INNER, listOf(bystander)) is PrivacyDecision.Hidden
            )
        }

        // Owner returns near their previous position and size with a new tracking ID: allowed to show.
        val returnedOwner = ownerFace(x = 0.52f, y = 0.48f, area = 0.11f, id = 3)
        policy.evaluate(t + 1500L, PrivacyPanel.INNER, listOf(returnedOwner))
        assertEquals(PrivacyDecision.Shown, policy.evaluate(t + 1650L, PrivacyPanel.INNER, listOf(returnedOwner)))
    }

    @Test fun secondFaceFacingFromSideTriggersOnlookerHideAndHold() {
        val policy = PrivacyPolicy()
        val t = showOwner(policy)

        // Onlooker on the right side (centerX = 0.85 -> dx = +0.7 -> +21 deg correction) looking back at screen (yaw = -20 deg).
        val onlooker = PrivacyFace(centerX = 0.85f, centerY = 0.4f, area = 0.02f, yawDeg = -20f, pitchDeg = 0f, trackingId = 2)
        assertTrue(policy.isFacing(onlooker, PrivacyPanel.INNER))

        assertEquals(PrivacyDecision.Shown, policy.evaluate(t + 50L, PrivacyPanel.INNER, listOf(ownerFace(), onlooker)))
        assertEquals(
            PrivacyDecision.Hidden(HideReason.Onlooker),
            policy.evaluate(t + 250L, PrivacyPanel.INNER, listOf(ownerFace(), onlooker))
        )

        // Onlooker leaves at t + 300: must stay hidden for ONLOOKER_HOLD_MS (1500 ms from last onlooker frame at t + 250).
        assertEquals(
            PrivacyDecision.Hidden(HideReason.Onlooker),
            policy.evaluate(t + 1000L, PrivacyPanel.INNER, listOf(ownerFace()))
        )
        assertEquals(
            PrivacyDecision.Hidden(HideReason.Onlooker),
            policy.evaluate(t + 1749L, PrivacyPanel.INNER, listOf(ownerFace()))
        )
        // After hold expires (t + 1750), normal SHOW_DELAY_MS applies.
        assertTrue(policy.evaluate(t + 1750L, PrivacyPanel.INNER, listOf(ownerFace())) is PrivacyDecision.Hidden)
        assertEquals(
            PrivacyDecision.Shown,
            policy.evaluate(t + 1750L + PrivacyConfig.SHOW_DELAY_MS, PrivacyPanel.INNER, listOf(ownerFace()))
        )
    }

    @Test fun secondFaceTurnedAwayDoesNotHideScreen() {
        val policy = PrivacyPolicy()
        val t = showOwner(policy)

        // Person on the right side looking further right (yaw = +35 deg, corrected = +56 deg): not looking at screen.
        val passerby = PrivacyFace(centerX = 0.85f, centerY = 0.5f, area = 0.03f, yawDeg = 35f, pitchDeg = 0f, trackingId = 2)
        assertFalse(policy.isFacing(passerby, PrivacyPanel.INNER))

        for (dt in listOf(50L, 150L, 300L, 600L)) {
            assertEquals(PrivacyDecision.Shown, policy.evaluate(t + dt, PrivacyPanel.INNER, listOf(ownerFace(), passerby)))
        }
    }

    @Test fun tinyDistantFaceIsIgnoredAsOnlooker() {
        val policy = PrivacyPolicy()
        val t = showOwner(policy)

        val distant = PrivacyFace(centerX = 0.55f, centerY = 0.45f, area = 0.001f, yawDeg = 0f, pitchDeg = 0f, trackingId = 9)
        for (dt in listOf(50L, 200L, 400L)) {
            assertEquals(PrivacyDecision.Shown, policy.evaluate(t + dt, PrivacyPanel.INNER, listOf(ownerFace(), distant)))
        }
    }

    @Test fun malformedNaNAndNegativeInputsAreTreatedAsNoFace() {
        val policy = PrivacyPolicy()
        val t = showOwner(policy)

        val badFaces = listOf(
            PrivacyFace(Float.NaN, 0.5f, 0.1f, 0f, 0f, 1),
            PrivacyFace(0.5f, 0.5f, -0.05f, 0f, 0f, 1),
            PrivacyFace(0.5f, 0.5f, 0f, 0f, 0f, 1),
            PrivacyFace(0.5f, 0.5f, 0.1f, Float.NaN, 0f, 1),
            PrivacyFace(0.5f, 0.5f, 0.1f, 0f, Float.POSITIVE_INFINITY, 1)
        )
        policy.evaluate(t + 50L, PrivacyPanel.INNER, badFaces)
        assertEquals(
            PrivacyDecision.Hidden(HideReason.NoOwner),
            policy.evaluate(t + 250L, PrivacyPanel.INNER, badFaces)
        )
    }

    @Test fun staleFramesFailOpenWhenShownAndStayHiddenWhenHidden() {
        val shownPolicy = PrivacyPolicy()
        val t = showOwner(shownPolicy)
        // Brief pending hide interrupted by camera stall: after STALE_HOLD_MS, fails open (Shown).
        shownPolicy.evaluate(t + 50L, PrivacyPanel.INNER, emptyList())
        assertEquals(PrivacyDecision.Shown, shownPolicy.evaluateStale(t + 50L + PrivacyConfig.STALE_HOLD_MS + 100L))

        val hiddenPolicy = PrivacyPolicy()
        hiddenPolicy.evaluate(0L, PrivacyPanel.INNER, emptyList())
        assertTrue(hiddenPolicy.evaluateStale(5000L) is PrivacyDecision.Hidden)
    }

    @Test fun panelSwitchWhileHiddenStaysHiddenUntilOwnerFacesNewPanel() {
        val policy = PrivacyPolicy()
        val t = showOwner(policy, panel = PrivacyPanel.INNER)

        // Hide due to looking away.
        policy.evaluate(t + 50L, PrivacyPanel.INNER, listOf(ownerFace(yaw = 40f)))
        assertEquals(
            PrivacyDecision.Hidden(HideReason.LookingAway),
            policy.evaluate(t + 250L, PrivacyPanel.INNER, listOf(ownerFace(yaw = 40f)))
        )

        // Switch to cover: stays hidden with Switching even if frames are stale.
        assertEquals(PrivacyDecision.Hidden(HideReason.Switching), policy.onPanelSwitch(PrivacyPanel.COVER, t + 300L))
        assertEquals(PrivacyDecision.Hidden(HideReason.Switching), policy.evaluateStale(t + 1500L))

        // Owner faces the cover camera: shows after SHOW_DELAY_MS.
        policy.evaluate(t + 1600L, PrivacyPanel.COVER, listOf(ownerFace(id = 10)))
        assertEquals(
            PrivacyDecision.Shown,
            policy.evaluate(t + 1600L + PrivacyConfig.SHOW_DELAY_MS, PrivacyPanel.COVER, listOf(ownerFace(id = 10)))
        )
    }

    @Test fun alternatingFramesDoNotFlickerBetweenShownAndHidden() {
        val policy = PrivacyPolicy()
        val t = showOwner(policy)

        // Alternate facing and not-facing every 67 ms (~15 fps): neither hide nor show delay is ever met.
        var now = t
        for (i in 0 until 20) {
            now += 67L
            val face = if (i % 2 == 0) ownerFace(yaw = 40f) else ownerFace(yaw = 0f)
            assertEquals("flickered at frame $i", PrivacyDecision.Shown, policy.evaluate(now, PrivacyPanel.INNER, listOf(face)))
        }
    }

    @Test fun configUpdateAppliesCalibrationAndOnlookerToggleWithoutReset() {
        val policy = PrivacyPolicy()
        val t = showOwner(policy)

        // Disable onlooker hiding and shift cover calibration center by +15 deg yaw.
        policy.updateConfig(
            policy.config.copy(
                hideOnOnlooker = false,
                centerYawCoverDeg = 15f
            )
        )
        val onlooker = PrivacyFace(centerX = 0.85f, centerY = 0.4f, area = 0.02f, yawDeg = -20f, pitchDeg = 0f, trackingId = 2)
        policy.evaluate(t + 50L, PrivacyPanel.INNER, listOf(ownerFace(), onlooker))
        assertEquals(PrivacyDecision.Shown, policy.evaluate(t + 300L, PrivacyPanel.INNER, listOf(ownerFace(), onlooker)))

        // With +15 deg cover center and 20 deg cone, yaw = 30 deg is facing on COVER, not on INNER.
        val tilted = ownerFace(yaw = 30f)
        assertTrue(policy.isFacing(tilted, PrivacyPanel.COVER))
        assertFalse(policy.isFacing(tilted, PrivacyPanel.INNER))
    }
}
