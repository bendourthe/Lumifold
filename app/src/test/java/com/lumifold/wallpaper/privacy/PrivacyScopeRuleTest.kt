package com.lumifold.wallpaper.privacy

import org.junit.Assert.*
import org.junit.Test

class PrivacyScopeRuleTest {
    @Test fun scopeMatchesRequestedPanelOnly() {
        assertTrue(PrivacyScopeRule.isPanelInScope(innerPanel = true, scope = PrivacyScope.INNER))
        assertFalse(PrivacyScopeRule.isPanelInScope(innerPanel = false, scope = PrivacyScope.INNER))
        assertFalse(PrivacyScopeRule.isPanelInScope(innerPanel = true, scope = PrivacyScope.COVER))
        assertTrue(PrivacyScopeRule.isPanelInScope(innerPanel = false, scope = PrivacyScope.COVER))
        assertTrue(PrivacyScopeRule.isPanelInScope(innerPanel = true, scope = PrivacyScope.BOTH))
        assertTrue(PrivacyScopeRule.isPanelInScope(innerPanel = false, scope = PrivacyScope.BOTH))
    }

    @Test fun shadeHidesOnlyWhenRunningUnpausedUnlockedInScopeAndDecisionHidden() {
        assertTrue(
            PrivacyScopeRule.shouldShade(
                running = true,
                pausedReason = null,
                decision = PrivacyDecision.Hidden(HideReason.LookingAway),
                innerPanel = true,
                scope = PrivacyScope.INNER,
                keyguardLocked = false,
                displayOn = true,
                interactive = true
            )
        )
        assertFalse(
            PrivacyScopeRule.shouldShade(
                running = true,
                pausedReason = null,
                decision = PrivacyDecision.Shown,
                innerPanel = true,
                scope = PrivacyScope.INNER,
                keyguardLocked = false,
                displayOn = true,
                interactive = true
            )
        )
    }

    @Test fun keyguardLockedKeepsLockScreenVisiblePerGrillDecision() {
        assertFalse(
            PrivacyScopeRule.shouldShade(
                running = true,
                pausedReason = null,
                decision = PrivacyDecision.Hidden(HideReason.NoOwner),
                innerPanel = false,
                scope = PrivacyScope.BOTH,
                keyguardLocked = true,
                displayOn = true,
                interactive = true
            )
        )
    }

    @Test fun pausedCameraInUseFailsOpenPerGrillDecision() {
        assertFalse(
            PrivacyScopeRule.shouldShade(
                running = true,
                pausedReason = PauseReason.CameraInUse,
                decision = PrivacyDecision.Hidden(HideReason.NoOwner),
                innerPanel = true,
                scope = PrivacyScope.BOTH,
                keyguardLocked = false,
                displayOn = true,
                interactive = true
            )
        )
    }

    @Test fun outOfScopePanelOrStoppedServiceNeverShades() {
        assertFalse(
            PrivacyScopeRule.shouldShade(
                running = true,
                pausedReason = null,
                decision = PrivacyDecision.Hidden(HideReason.Onlooker),
                innerPanel = false,
                scope = PrivacyScope.INNER,
                keyguardLocked = false,
                displayOn = true,
                interactive = true
            )
        )
        assertFalse(
            PrivacyScopeRule.shouldShade(
                running = false,
                pausedReason = null,
                decision = PrivacyDecision.Hidden(HideReason.NoOwner),
                innerPanel = true,
                scope = PrivacyScope.BOTH,
                keyguardLocked = false,
                displayOn = true,
                interactive = true
            )
        )
    }
}
