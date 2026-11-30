package com.lumifold.wallpaper.privacy

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/** Which Pixel foldable panel the front camera is watching. */
enum class PrivacyPanel { INNER, COVER }

/** Which sensor drives Virtual Privacy Screen. */
enum class PrivacyMode(val key: String) {
    TILT("TILT"),
    CAMERA("CAMERA");

    companion object {
        fun fromKey(raw: String?): PrivacyMode =
            entries.firstOrNull { it.key == raw } ?: TILT
    }
}

/** Normalized face observation from ML Kit, decoupled from Android types for unit testing. */
data class PrivacyFace(
    val centerX: Float,
    val centerY: Float,
    val area: Float,
    val yawDeg: Float,
    val pitchDeg: Float,
    val trackingId: Int? = null
)

/** Why the privacy shade is dimming or hiding the lit panel. */
enum class HideReason { NoOwner, LookingAway, Onlooker, Switching, TiltedAway }

/** Output of [PrivacyPolicy] for a given timestamp, with continuous [dimLevel] in `0f..1f`. */
sealed class PrivacyDecision {
    abstract val dimLevel: Float

    data object Shown : PrivacyDecision() {
        override val dimLevel: Float = 0f
    }

    /** Progressive dimming like a physical privacy film (`0f < dimLevel < 1f`). */
    data class Dimmed(
        override val dimLevel: Float,
        val reason: HideReason
    ) : PrivacyDecision()

    data class Hidden(val reason: HideReason) : PrivacyDecision() {
        override val dimLevel: Float = 1f
    }
}

/** Tunable thresholds and calibration offsets for [PrivacyPolicy]. */
data class PrivacyConfig(
    val yawHalfAngleDeg: Float = DEFAULT_YAW_HALF_ANGLE_DEG,
    val pitchHalfAngleDeg: Float = DEFAULT_PITCH_HALF_ANGLE_DEG,
    val fullDimAngleDeg: Float = DEFAULT_FULL_DIM_ANGLE_DEG,
    val centerYawInnerDeg: Float = 0f,
    val centerPitchInnerDeg: Float = 0f,
    val centerYawCoverDeg: Float = 0f,
    val centerPitchCoverDeg: Float = 0f,
    val bearingCorrectionDegPerHalfFrame: Float = DEFAULT_BEARING_CORRECTION_DEG,
    val minOnlookerArea: Float = DEFAULT_MIN_ONLOOKER_AREA,
    val hideDelayMs: Long = HIDE_DELAY_MS,
    val showDelayMs: Long = SHOW_DELAY_MS,
    val onlookerHoldMs: Long = ONLOOKER_HOLD_MS,
    val staleHoldMs: Long = STALE_HOLD_MS,
    val anchorExpireMs: Long = ANCHOR_EXPIRE_MS,
    val hideOnOnlooker: Boolean = true,
    val reacquireCenterTol: Float = DEFAULT_REACQUIRE_CENTER_TOL,
    val reacquireAreaRatioMin: Float = DEFAULT_REACQUIRE_AREA_RATIO_MIN,
    val reacquireAreaRatioMax: Float = DEFAULT_REACQUIRE_AREA_RATIO_MAX
) {
    companion object {
        const val DEFAULT_YAW_HALF_ANGLE_DEG = 26f
        const val DEFAULT_PITCH_HALF_ANGLE_DEG = 26f
        const val DEFAULT_FULL_DIM_ANGLE_DEG = 56f
        const val DEFAULT_BEARING_CORRECTION_DEG = 12f
        const val DEFAULT_MIN_ONLOOKER_AREA = 0.004f
        const val HIDE_DELAY_MS = 250L
        const val SHOW_DELAY_MS = 120L
        const val ONLOOKER_HOLD_MS = 1500L
        const val STALE_HOLD_MS = 600L
        const val ANCHOR_EXPIRE_MS = 3000L
        const val DEFAULT_REACQUIRE_CENTER_TOL = 0.28f
        const val DEFAULT_REACQUIRE_AREA_RATIO_MIN = 0.40f
        const val DEFAULT_REACQUIRE_AREA_RATIO_MAX = 2.5f
    }
}

/**
 * Pure decision state machine mapping per-frame face detections to [PrivacyDecision.Shown],
 * progressive [PrivacyDecision.Dimmed], or full [PrivacyDecision.Hidden].
 */
class PrivacyPolicy(initialConfig: PrivacyConfig = PrivacyConfig()) {
    var config: PrivacyConfig = initialConfig
        private set

    private var decision: PrivacyDecision = PrivacyDecision.Shown
    private var lastPanel: PrivacyPanel? = null
    private var lastFrameMs: Long = Long.MIN_VALUE

    private var ownerId: Int? = null
    private var hasOwnerAnchor: Boolean = false
    private var lastOwnerSeenMs: Long = Long.MIN_VALUE
    private var lastOwnerX: Float = 0.5f
    private var lastOwnerY: Float = 0.5f
    private var lastOwnerArea: Float = 0f

    private var pendingHideSince: Long = Long.MIN_VALUE
    private var pendingShowSince: Long = Long.MIN_VALUE
    private var onlookerHoldUntil: Long = Long.MIN_VALUE

    /** Current decision without advancing time. */
    val currentDecision: PrivacyDecision get() = decision

    /** Updates policy parameters in place when user preferences change. */
    fun updateConfig(newConfig: PrivacyConfig) {
        config = newConfig
    }

    /** Clears all tracking and timing state back to clear shown state. */
    fun reset() {
        decision = PrivacyDecision.Shown
        lastPanel = null
        lastFrameMs = Long.MIN_VALUE
        clearOwner()
        clearPending()
        onlookerHoldUntil = Long.MIN_VALUE
    }

    /** Called when the user taps a dimmed/hidden screen to restore brightness and re-acquire cleanly. */
    fun onUserTapRestore(nowMs: Long) {
        clearOwner()
        clearPending()
        onlookerHoldUntil = Long.MIN_VALUE
        decision = PrivacyDecision.Shown
        lastFrameMs = nowMs
    }

    /**
     * Signals a panel switch before the new panel's camera delivers its first frame.
     * If the panel was already hidden, it stays hidden ([HideReason.Switching]) until the owner
     * faces the new panel so content never flashes during camera rebind.
     */
    fun onPanelSwitch(panel: PrivacyPanel, nowMs: Long): PrivacyDecision {
        if (lastPanel != panel) {
            lastPanel = panel
            clearOwner()
            clearPending()
            if (decision is PrivacyDecision.Hidden) {
                decision = PrivacyDecision.Hidden(HideReason.Switching)
            }
        }
        lastFrameMs = nowMs
        return decision
    }

    /**
     * Evaluates one analyzed camera frame at [nowMs] for [panel].
     * Malformed faces (NaN/infinite angles or coordinates, non-positive area) are ignored.
     */
    fun evaluate(nowMs: Long, panel: PrivacyPanel, rawFaces: List<PrivacyFace>): PrivacyDecision {
        if (lastPanel != null && lastPanel != panel) {
            onPanelSwitch(panel, nowMs)
        } else {
            lastPanel = panel
        }
        lastFrameMs = nowMs

        val faces = rawFaces.filter(::isValidFace)
        val owner = resolveOwner(faces, panel, nowMs)

        val onlookerPresent = owner != null && config.hideOnOnlooker && faces.any { face ->
            face !== owner &&
                (owner.trackingId == null || face.trackingId != owner.trackingId) &&
                face.area >= config.minOnlookerArea &&
                isFacing(face, panel)
        }

        val rawDecision: PrivacyDecision = when {
            owner == null -> PrivacyDecision.Hidden(HideReason.NoOwner)
            onlookerPresent -> {
                onlookerHoldUntil = maxOf(onlookerHoldUntil, nowMs + config.onlookerHoldMs)
                PrivacyDecision.Hidden(HideReason.Onlooker)
            }
            else -> {
                val dim = computeDimForAngle(owner, panel)
                when {
                    dim <= 0.01f -> PrivacyDecision.Shown
                    dim >= 0.96f -> PrivacyDecision.Hidden(HideReason.LookingAway)
                    else -> PrivacyDecision.Dimmed(dim, HideReason.LookingAway)
                }
            }
        }

        return applyHysteresis(nowMs, rawDecision)
    }

    /**
     * Evaluates elapsed time when no camera frame has arrived.
     * If hidden, stays hidden until a fresh frame shows the owner facing the panel.
     * If shown or dimmed, fails open to [PrivacyDecision.Shown] after [PrivacyConfig.staleHoldMs].
     */
    fun evaluateStale(nowMs: Long): PrivacyDecision {
        if (lastFrameMs == Long.MIN_VALUE) return decision
        val elapsed = (nowMs - lastFrameMs).coerceAtLeast(0L)
        if (elapsed <= config.staleHoldMs) return decision
        return when (decision) {
            is PrivacyDecision.Hidden -> {
                pendingShowSince = Long.MIN_VALUE
                decision
            }
            is PrivacyDecision.Shown, is PrivacyDecision.Dimmed -> {
                pendingHideSince = Long.MIN_VALUE
                decision = PrivacyDecision.Shown
                decision
            }
        }
    }

    /** Returns true when [face] is within the clear facing cone of [panel]. */
    fun isFacing(face: PrivacyFace, panel: PrivacyPanel): Boolean {
        if (!isValidFace(face)) return false
        return angularDeviationDeg(face, panel) <= max(config.yawHalfAngleDeg, config.pitchHalfAngleDeg)
    }

    /** Computes progressive dimness (`0f..1f`) from [face]'s angular deviation relative to [panel]. */
    fun computeDimForAngle(face: PrivacyFace, panel: PrivacyPanel): Float {
        if (!isValidFace(face)) return 1f
        val clearDeg = max(config.yawHalfAngleDeg, config.pitchHalfAngleDeg)
        val fullDeg = config.fullDimAngleDeg.coerceAtLeast(clearDeg + 10f)
        val dev = angularDeviationDeg(face, panel)
        return smoothAngleDim(dev, clearDeg, fullDeg)
    }

    private fun angularDeviationDeg(face: PrivacyFace, panel: PrivacyPanel): Float {
        val (centerYaw, centerPitch) = when (panel) {
            PrivacyPanel.INNER -> config.centerYawInnerDeg to config.centerPitchInnerDeg
            PrivacyPanel.COVER -> config.centerYawCoverDeg to config.centerPitchCoverDeg
        }
        val normalizedOffsetX = (face.centerX - 0.5f) * 2f
        val effectiveYaw = face.yawDeg + normalizedOffsetX * config.bearingCorrectionDegPerHalfFrame
        val yawDev = abs(effectiveYaw - centerYaw)
        val pitchDev = abs(face.pitchDeg - centerPitch)
        return max(yawDev, pitchDev)
    }

    private fun resolveOwner(faces: List<PrivacyFace>, panel: PrivacyPanel, nowMs: Long): PrivacyFace? {
        if (faces.isEmpty()) {
            ownerId = null
            if (hasOwnerAnchor && lastOwnerSeenMs != Long.MIN_VALUE && nowMs - lastOwnerSeenMs >= config.anchorExpireMs) {
                clearOwner()
            }
            return null
        }

        val currentId = ownerId
        if (currentId != null) {
            val tracked = faces.firstOrNull { it.trackingId == currentId }
            if (tracked != null) {
                recordOwnerAnchor(tracked, nowMs)
                return tracked
            }
            ownerId = null
        }

        val clearOrPartial = faces.filter { computeDimForAngle(it, panel) < 0.96f }
        if (clearOrPartial.isEmpty()) return null

        // Never lock out a lone person looking at their own phone: only apply the position/size
        // anchor guard when multiple faces are present or when the anchor is still fresh and a
        // clearly different bystander remained after the owner left.
        val anchorExpired = lastOwnerSeenMs == Long.MIN_VALUE || nowMs - lastOwnerSeenMs >= config.anchorExpireMs
        val candidate = when {
            !hasOwnerAnchor || anchorExpired -> clearOrPartial.maxByOrNull { it.area }
            faces.size == 1 -> {
                val lone = clearOrPartial.first()
                if (isNearOwnerAnchor(lone) || isFacing(lone, panel)) lone else null
            }
            else -> clearOrPartial.filter(::isNearOwnerAnchor).maxByOrNull { it.area }
        } ?: return null

        ownerId = candidate.trackingId
        recordOwnerAnchor(candidate, nowMs)
        return candidate
    }

    private fun isNearOwnerAnchor(face: PrivacyFace): Boolean {
        if (!hasOwnerAnchor || lastOwnerArea <= 0f) return true
        val distance = hypot(face.centerX - lastOwnerX, face.centerY - lastOwnerY)
        val ratio = face.area / lastOwnerArea
        return distance <= config.reacquireCenterTol &&
            ratio in config.reacquireAreaRatioMin..config.reacquireAreaRatioMax
    }

    private fun recordOwnerAnchor(face: PrivacyFace, nowMs: Long) {
        hasOwnerAnchor = true
        lastOwnerSeenMs = nowMs
        lastOwnerX = face.centerX
        lastOwnerY = face.centerY
        lastOwnerArea = face.area
    }

    private fun clearOwner() {
        ownerId = null
        hasOwnerAnchor = false
        lastOwnerSeenMs = Long.MIN_VALUE
        lastOwnerX = 0.5f
        lastOwnerY = 0.5f
        lastOwnerArea = 0f
    }

    private fun clearPending() {
        pendingHideSince = Long.MIN_VALUE
        pendingShowSince = Long.MIN_VALUE
    }

    private fun applyHysteresis(nowMs: Long, raw: PrivacyDecision): PrivacyDecision {
        // Respect active onlooker hold window before allowing any brighten.
        if (onlookerHoldUntil != Long.MIN_VALUE && nowMs < onlookerHoldUntil && raw !is PrivacyDecision.Hidden) {
            pendingShowSince = Long.MIN_VALUE
            decision = PrivacyDecision.Hidden(HideReason.Onlooker)
            return decision
        }

        // Progressive dimming tracks continuously without snap-to-black hysteresis, while full
        // blackout (NoOwner / Onlooker / steep angle) still waits hideDelayMs from Shown.
        if (raw is PrivacyDecision.Dimmed) {
            pendingHideSince = Long.MIN_VALUE
            pendingShowSince = Long.MIN_VALUE
            decision = raw
            return decision
        }

        return when (decision) {
            is PrivacyDecision.Shown -> {
                if (raw is PrivacyDecision.Shown) {
                    pendingHideSince = Long.MIN_VALUE
                    decision
                } else {
                    if (pendingHideSince == Long.MIN_VALUE) pendingHideSince = nowMs
                    if (nowMs - pendingHideSince >= config.hideDelayMs) {
                        decision = raw
                        clearPending()
                    }
                    decision
                }
            }
            is PrivacyDecision.Dimmed -> {
                if (raw is PrivacyDecision.Shown) {
                    pendingHideSince = Long.MIN_VALUE
                    decision = PrivacyDecision.Shown
                    decision
                } else {
                    if (pendingHideSince == Long.MIN_VALUE) pendingHideSince = nowMs
                    if (nowMs - pendingHideSince >= config.hideDelayMs) {
                        decision = raw
                        clearPending()
                    }
                    decision
                }
            }
            is PrivacyDecision.Hidden -> {
                val currentReason = (decision as PrivacyDecision.Hidden).reason
                if (raw is PrivacyDecision.Hidden) {
                    pendingShowSince = Long.MIN_VALUE
                    decision = if (currentReason == HideReason.Onlooker && nowMs < onlookerHoldUntil) {
                        PrivacyDecision.Hidden(HideReason.Onlooker)
                    } else {
                        raw
                    }
                    decision
                } else {
                    if (pendingShowSince == Long.MIN_VALUE) pendingShowSince = nowMs
                    if (nowMs - pendingShowSince >= config.showDelayMs) {
                        decision = PrivacyDecision.Shown
                        onlookerHoldUntil = Long.MIN_VALUE
                        clearPending()
                    }
                    decision
                }
            }
        }
    }

    private fun isValidFace(face: PrivacyFace): Boolean =
        face.centerX.isFinite() &&
            face.centerY.isFinite() &&
            face.area.isFinite() &&
            face.yawDeg.isFinite() &&
            face.pitchDeg.isFinite() &&
            face.centerX in 0f..1f &&
            face.centerY in 0f..1f &&
            face.area > 0f &&
            face.area <= 1f

    companion object {
        /** Smoothstep curve from 0% dim at [clearDeg] to 94% at [fullDeg], and 100% past [fullDeg]. */
        fun smoothAngleDim(angleDeg: Float, clearDeg: Float, fullDeg: Float): Float {
            if (!angleDeg.isFinite() || angleDeg <= clearDeg) return 0f
            if (angleDeg >= fullDeg) return 1f
            val t = ((angleDeg - clearDeg) / (fullDeg - clearDeg)).coerceIn(0f, 1f)
            return (t * t * (3f - 2f * t)) * 0.94f
        }
    }
}
