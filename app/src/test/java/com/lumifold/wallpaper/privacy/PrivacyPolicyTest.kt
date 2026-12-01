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

    @Test fun ownerWithinClearConeStaysFullyClear() {
        val policy = PrivacyPolicy()
        assertEquals(PrivacyDecision.Shown, policy.evaluate(0L, PrivacyPanel.INNER, listOf(ownerFace(yaw = -22f))))
        assertEquals(0f, policy.currentDecision.dimLevel, 0f)
    }

    @Test fun gradualDimmingIncreasesSmoothlyWithAngleAndRestoresWhenFacingAgain() {
        val policy = PrivacyPolicy()
        assertEquals(PrivacyDecision.Shown, policy.evaluate(0L, PrivacyPanel.INNER, listOf(ownerFace(yaw = 0f))))

        // Mid-fade angle (41 deg is halfway between 26 deg clear and 56 deg full dim).
        val mid = policy.evaluate(100L, PrivacyPanel.INNER, listOf(ownerFace(yaw = 41f)))
        assertTrue("expected progressive Dimmed, got $mid", mid is PrivacyDecision.Dimmed)
        assertTrue("expected partial dim in 0.2..0.8, got ${mid.dimLevel}", mid.dimLevel in 0.2f..0.8f)

        // Steep angle (>= 56 deg) transitions to full Hidden after HIDE_DELAY_MS.
        policy.evaluate(200L, PrivacyPanel.INNER, listOf(ownerFace(yaw = 65f)))
        val hidden = policy.evaluate(200L + PrivacyConfig.HIDE_DELAY_MS, PrivacyPanel.INNER, listOf(ownerFace(yaw = 65f)))
        assertEquals(PrivacyDecision.Hidden(HideReason.LookingAway), hidden)

        // Looking back restores after SHOW_DELAY_MS.
        policy.evaluate(600L, PrivacyPanel.INNER, listOf(ownerFace(yaw = 0f)))
        assertEquals(
            PrivacyDecision.Shown,
            policy.evaluate(600L + PrivacyConfig.SHOW_DELAY_MS, PrivacyPanel.INNER, listOf(ownerFace(yaw = 0f)))
        )
    }

    @Test fun loneUserNeverGetsPermanentlyLockedOutAfterBriefDropout() {
        val policy = PrivacyPolicy()
        policy.evaluate(0L, PrivacyPanel.COVER, listOf(ownerFace(x = 0.5f, area = 0.10f, id = 1)))

        // Brief dropout hides the screen.
        policy.evaluate(100L, PrivacyPanel.COVER, emptyList())
        assertEquals(
            PrivacyDecision.Hidden(HideReason.NoOwner),
            policy.evaluate(100L + PrivacyConfig.HIDE_DELAY_MS, PrivacyPanel.COVER, emptyList())
        )

        // User shifts position/ID slightly and faces the phone alone: must recover smoothly.
        val shifted = ownerFace(x = 0.25f, y = 0.35f, area = 0.08f, yaw = -5f, id = 99)
        policy.evaluate(600L, PrivacyPanel.COVER, listOf(shifted))
        assertEquals(
            PrivacyDecision.Shown,
            policy.evaluate(600L + PrivacyConfig.SHOW_DELAY_MS, PrivacyPanel.COVER, listOf(shifted))
        )
    }

    @Test fun userTapRestoreImmediatelyClearsHiddenAndOnlookerHold() {
        val policy = PrivacyPolicy()
        policy.evaluate(0L, PrivacyPanel.INNER, listOf(ownerFace()))
        val onlooker = PrivacyFace(0.85f, 0.4f, 0.02f, -10f, 0f, 2)
        policy.evaluate(100L, PrivacyPanel.INNER, listOf(ownerFace(), onlooker))
        assertEquals(
            PrivacyDecision.Hidden(HideReason.Onlooker),
            policy.evaluate(100L + PrivacyConfig.HIDE_DELAY_MS, PrivacyPanel.INNER, listOf(ownerFace(), onlooker))
        )

        policy.onUserTapRestore(500L)
        assertEquals(PrivacyDecision.Shown, policy.currentDecision)
        assertEquals(PrivacyDecision.Shown, policy.evaluate(550L, PrivacyPanel.INNER, listOf(ownerFace())))
    }

    @Test fun secondFaceFacingFromSideTriggersOnlookerHideAndHold() {
        val policy = PrivacyPolicy()
        policy.evaluate(0L, PrivacyPanel.INNER, listOf(ownerFace()))

        val onlooker = PrivacyFace(centerX = 0.85f, centerY = 0.4f, area = 0.02f, yawDeg = -10f, pitchDeg = 0f, trackingId = 2)
        assertTrue(policy.isFacing(onlooker, PrivacyPanel.INNER))

        policy.evaluate(100L, PrivacyPanel.INNER, listOf(ownerFace(), onlooker))
        val hiddenAt = 100L + PrivacyConfig.HIDE_DELAY_MS
        assertEquals(
            PrivacyDecision.Hidden(HideReason.Onlooker),
            policy.evaluate(hiddenAt, PrivacyPanel.INNER, listOf(ownerFace(), onlooker))
        )

        // Onlooker leaves: stays hidden for ONLOOKER_HOLD_MS (1500 ms).
        assertEquals(
            PrivacyDecision.Hidden(HideReason.Onlooker),
            policy.evaluate(hiddenAt + 1000L, PrivacyPanel.INNER, listOf(ownerFace()))
        )
        // After hold expires, normal SHOW_DELAY_MS applies.
        val holdEnd = hiddenAt + PrivacyConfig.ONLOOKER_HOLD_MS
        policy.evaluate(holdEnd, PrivacyPanel.INNER, listOf(ownerFace()))
        assertEquals(
            PrivacyDecision.Shown,
            policy.evaluate(holdEnd + PrivacyConfig.SHOW_DELAY_MS, PrivacyPanel.INNER, listOf(ownerFace()))
        )
    }

    @Test fun secondFaceTurnedAwayOrTinyDistantFaceDoesNotHideScreen() {
        val policy = PrivacyPolicy()
        policy.evaluate(0L, PrivacyPanel.INNER, listOf(ownerFace()))

        val passerby = PrivacyFace(centerX = 0.85f, centerY = 0.5f, area = 0.03f, yawDeg = 40f, pitchDeg = 0f, trackingId = 2)
        val distant = PrivacyFace(centerX = 0.55f, centerY = 0.45f, area = 0.001f, yawDeg = 0f, pitchDeg = 0f, trackingId = 9)
        for (dt in listOf(50L, 200L, 500L)) {
            assertEquals(PrivacyDecision.Shown, policy.evaluate(dt, PrivacyPanel.INNER, listOf(ownerFace(), passerby, distant)))
        }
    }

    @Test fun malformedNaNAndNegativeInputsAreTreatedAsNoFace() {
        val policy = PrivacyPolicy()
        policy.evaluate(0L, PrivacyPanel.INNER, listOf(ownerFace()))

        val badFaces = listOf(
            PrivacyFace(Float.NaN, 0.5f, 0.1f, 0f, 0f, 1),
            PrivacyFace(0.5f, 0.5f, -0.05f, 0f, 0f, 1),
            PrivacyFace(0.5f, 0.5f, 0f, 0f, 0f, 1),
            PrivacyFace(0.5f, 0.5f, 0.1f, Float.NaN, 0f, 1),
            PrivacyFace(0.5f, 0.5f, 0.1f, 0f, Float.POSITIVE_INFINITY, 1)
        )
        policy.evaluate(100L, PrivacyPanel.INNER, badFaces)
        assertEquals(
            PrivacyDecision.Hidden(HideReason.NoOwner),
            policy.evaluate(100L + PrivacyConfig.HIDE_DELAY_MS, PrivacyPanel.INNER, badFaces)
        )
    }

    @Test fun staleFramesFailOpenWhenShownAndStayHiddenWhenHidden() {
        val shownPolicy = PrivacyPolicy()
        shownPolicy.evaluate(0L, PrivacyPanel.INNER, listOf(ownerFace()))
        shownPolicy.evaluate(50L, PrivacyPanel.INNER, emptyList())
        assertEquals(PrivacyDecision.Shown, shownPolicy.evaluateStale(50L + PrivacyConfig.STALE_HOLD_MS + 100L))

        val hiddenPolicy = PrivacyPolicy()
        hiddenPolicy.evaluate(0L, PrivacyPanel.INNER, emptyList())
        hiddenPolicy.evaluate(PrivacyConfig.HIDE_DELAY_MS, PrivacyPanel.INNER, emptyList())
        assertTrue(hiddenPolicy.evaluateStale(5000L) is PrivacyDecision.Hidden)
    }

    @Test fun panelSwitchWhileHiddenStaysHiddenUntilOwnerFacesNewPanel() {
        val policy = PrivacyPolicy()
        policy.evaluate(0L, PrivacyPanel.INNER, listOf(ownerFace()))
        policy.evaluate(100L, PrivacyPanel.INNER, listOf(ownerFace(yaw = 65f)))
        assertEquals(
            PrivacyDecision.Hidden(HideReason.LookingAway),
            policy.evaluate(100L + PrivacyConfig.HIDE_DELAY_MS, PrivacyPanel.INNER, listOf(ownerFace(yaw = 65f)))
        )

        assertEquals(PrivacyDecision.Hidden(HideReason.Switching), policy.onPanelSwitch(PrivacyPanel.COVER, 500L))
        assertEquals(PrivacyDecision.Hidden(HideReason.Switching), policy.evaluateStale(1500L))

        policy.evaluate(1600L, PrivacyPanel.COVER, listOf(ownerFace(id = 10)))
        assertEquals(
            PrivacyDecision.Shown,
            policy.evaluate(1600L + PrivacyConfig.SHOW_DELAY_MS, PrivacyPanel.COVER, listOf(ownerFace(id = 10)))
        )
    }

    @Test fun alternatingFramesDoNotFlickerToFullHidden() {
        val policy = PrivacyPolicy()
        policy.evaluate(0L, PrivacyPanel.INNER, listOf(ownerFace()))

        var now = 0L
        for (i in 0 until 20) {
            now += 67L
            val list = if (i % 2 == 0) emptyList() else listOf(ownerFace())
            assertEquals("flickered at frame $i", PrivacyDecision.Shown, policy.evaluate(now, PrivacyPanel.INNER, list))
        }
    }
}
