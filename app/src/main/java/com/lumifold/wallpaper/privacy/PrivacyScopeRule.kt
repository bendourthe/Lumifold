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
     * Returns target shade alpha (`0f..1f`) for [PrivacyShade].
     * Per the 2026-11-30 grill decisions and user feedback:
     * - Keyguard (lock screen) stays visible so Face Unlock and PIN entry work normally.
     * - Camera-busy / paused states fail open (`0f`).
     * - Returns continuous proportional dim level (`0f..1f`) instead of binary on/off.
     */
    fun targetDimLevel(
        running: Boolean,
        pausedReason: PauseReason?,
        decision: PrivacyDecision,
        innerPanel: Boolean,
        scope: PrivacyScope,
        keyguardLocked: Boolean,
        displayOn: Boolean,
        interactive: Boolean
    ): Float {
        if (!running || pausedReason != null) return 0f
        if (!displayOn || !interactive || keyguardLocked) return 0f
        if (!isPanelInScope(innerPanel, scope)) return 0f
        return decision.dimLevel.coerceIn(0f, 1f)
    }

    fun shouldShade(
        running: Boolean,
        pausedReason: PauseReason?,
        decision: PrivacyDecision,
        innerPanel: Boolean,
        scope: PrivacyScope,
        keyguardLocked: Boolean,
        displayOn: Boolean,
        interactive: Boolean
    ): Boolean = targetDimLevel(
        running, pausedReason, decision, innerPanel, scope, keyguardLocked, displayOn, interactive
    ) > 0.01f
}
