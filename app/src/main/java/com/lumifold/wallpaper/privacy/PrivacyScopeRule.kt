package com.lumifold.wallpaper.privacy

/** Which foldable panel(s) the privacy shade is allowed to black out. */
enum class PrivacyScope(val key: String) {
    INNER("INNER"),
    COVER("COVER"),
    BOTH("BOTH");

    companion object {
        fun fromKey(raw: String?): PrivacyScope =
            entries.firstOrNull { it.key == raw } ?: BOTH
    }
}

/** Pure visibility decision for [PrivacyShade], unit-tested across panel scope and keyguard states. */
object PrivacyScopeRule {
    fun isPanelInScope(innerPanel: Boolean, scope: PrivacyScope): Boolean = when (scope) {
        PrivacyScope.INNER -> innerPanel
        PrivacyScope.COVER -> !innerPanel
        PrivacyScope.BOTH -> true
    }

    /**
     * Returns true when [PrivacyShade] should black out the lit panel.
     * Per the 2026-11-30 grill decisions:
     * - Keyguard (lock screen) stays visible so Face Unlock and PIN entry work normally.
     * - Camera-busy / paused states fail open (returns false).
     * - Stale frames while hidden keep the shade up; stale frames while shown fail open.
     */
    fun shouldShade(
        running: Boolean,
        pausedReason: PauseReason?,
        decision: PrivacyDecision,
        innerPanel: Boolean,
        scope: PrivacyScope,
        keyguardLocked: Boolean,
        displayOn: Boolean,
        interactive: Boolean
    ): Boolean {
        if (!running || pausedReason != null) return false
        if (!displayOn || !interactive || keyguardLocked) return false
        if (!isPanelInScope(innerPanel, scope)) return false
        return decision is PrivacyDecision.Hidden
    }
}
