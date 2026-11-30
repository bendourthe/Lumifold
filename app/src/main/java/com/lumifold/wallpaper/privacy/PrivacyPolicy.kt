package com.lumifold.wallpaper.privacy

import kotlin.math.abs
import kotlin.math.hypot

/** Which Pixel foldable panel the front camera is watching. */
enum class PrivacyPanel { INNER, COVER }

/** Normalized face observation from ML Kit, decoupled from Android types for unit testing. */
data class PrivacyFace(
    val centerX: Float,
    val centerY: Float,
    val area: Float,
    val yawDeg: Float,
    val pitchDeg: Float,
    val trackingId: Int? = null
)

/** Why the privacy shade is hiding the lit panel. */
enum class HideReason { NoOwner, LookingAway, Onlooker, Switching }

/** Output of [PrivacyPolicy] for a given timestamp. */
sealed class PrivacyDecision {
    data object Shown : PrivacyDecision()
    data class Hidden(val reason: HideReason) : PrivacyDecision()
}

/** Tunable thresholds and calibration offsets for [PrivacyPolicy]. */
data class PrivacyConfig(
    val yawHalfAngleDeg: Float = DEFAULT_YAW_HALF_ANGLE_DEG,
    val pitchHalfAngleDeg: Float = DEFAULT_PITCH_HALF_ANGLE_DEG,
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
    val hideOnOnlooker: Boolean = true,
    val reacquireCenterTol: Float = DEFAULT_REACQUIRE_CENTER_TOL,
    val reacquireAreaRatioMin: Float = DEFAULT_REACQUIRE_AREA_RATIO_MIN,
    val reacquireAreaRatioMax: Float = DEFAULT_REACQUIRE_AREA_RATIO_MAX
) {
    companion object {
        const val DEFAULT_YAW_HALF_ANGLE_DEG = 20f
        const val DEFAULT_PITCH_HALF_ANGLE_DEG = 20f
        const val DEFAULT_BEARING_CORRECTION_DEG = 30f
        const val DEFAULT_MIN_ONLOOKER_AREA = 0.004f
        const val HIDE_DELAY_MS = 200L
        const val SHOW_DELAY_MS = 150L
        const val ONLOOKER_HOLD_MS = 1500L
        const val STALE_HOLD_MS = 600L
        const val DEFAULT_REACQUIRE_CENTER_TOL = 0.25f
        const val DEFAULT_REACQUIRE_AREA_RATIO_MIN = 0.45f
        const val DEFAULT_REACQUIRE_AREA_RATIO_MAX = 2.2f
    }
}

/**
 * Pure decision state machine mapping per-frame face detections to [PrivacyDecision.Shown] or
 * [PrivacyDecision.Hidden]. Applies owner tracking, bearing-corrected facing checks, onlooker
 * holds, hide/show hysteresis, and fail-open stale-frame handling.
 */
class PrivacyPolicy(initialConfig: PrivacyConfig = PrivacyConfig()) {
    var config: PrivacyConfig = initialConfig
        private set

    private var decision: PrivacyDecision = PrivacyDecision.Hidden(HideReason.NoOwner)
    private var lastPanel: PrivacyPanel? = null
    private var lastFrameMs: Long = Long.MIN_VALUE

    private var ownerId: Int? = null
    private var hasOwnerAnchor: Boolean = false
    private var lastOwnerX: Float = 0.5f
    private var lastOwnerY: Float = 0.5f
    private var lastOwnerArea: Float = 0f

    private var pendingHideSince: Long = Long.MIN_VALUE
    private var pendingHideReason: HideReason? = null
    private var pendingShowSince: Long = Long.MIN_VALUE
    private var onlookerHoldUntil: Long = Long.MIN_VALUE

    /** Current decision without advancing time. */
    val currentDecision: PrivacyDecision get() = decision

    /** Updates policy parameters in place when user preferences change. */
    fun updateConfig(newConfig: PrivacyConfig) {
        config = newConfig
    }

    /** Clears all tracking and timing state back to initial hidden state. */
    fun reset() {
        decision = PrivacyDecision.Hidden(HideReason.NoOwner)
        lastPanel = null
        lastFrameMs = Long.MIN_VALUE
        clearOwner()
        clearPending()
        onlookerHoldUntil = Long.MIN_VALUE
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
        val owner = resolveOwner(faces, panel)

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
            !isFacing(owner, panel) -> PrivacyDecision.Hidden(HideReason.LookingAway)
            else -> PrivacyDecision.Shown
        }

        return applyHysteresis(nowMs, rawDecision)
    }

    /**
     * Evaluates elapsed time when no camera frame has arrived.
     * If hidden, stays hidden until a fresh frame shows the owner facing the panel.
     * If shown, holds for [PrivacyConfig.staleHoldMs] and then fails open (stays shown, clearing
     * any half-elapsed hide timer) per the camera-busy grill decision.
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
            is PrivacyDecision.Shown -> {
                pendingHideSince = Long.MIN_VALUE
                pendingHideReason = null
                decision
            }
        }
    }

    /** Returns true when [face] is turned toward [panel] within the calibrated facing cone. */
    fun isFacing(face: PrivacyFace, panel: PrivacyPanel): Boolean {
        if (!isValidFace(face)) return false
        val (centerYaw, centerPitch) = when (panel) {
            PrivacyPanel.INNER -> config.centerYawInnerDeg to config.centerPitchInnerDeg
            PrivacyPanel.COVER -> config.centerYawCoverDeg to config.centerPitchCoverDeg
        }
        // A face off to one side of the camera axis must turn back toward center to look at the screen.
        val normalizedOffsetX = (face.centerX - 0.5f) * 2f
        val effectiveYaw = face.yawDeg + normalizedOffsetX * config.bearingCorrectionDegPerHalfFrame
        return abs(effectiveYaw - centerYaw) <= config.yawHalfAngleDeg &&
            abs(face.pitchDeg - centerPitch) <= config.pitchHalfAngleDeg
    }

    private fun resolveOwner(faces: List<PrivacyFace>, panel: PrivacyPanel): PrivacyFace? {
        if (faces.isEmpty()) {
            ownerId = null
            return null
        }

        val currentId = ownerId
        if (currentId != null) {
            val tracked = faces.firstOrNull { it.trackingId == currentId }
            if (tracked != null) {
                recordOwnerAnchor(tracked)
                return tracked
            }
            // Owner's tracking ID disappeared: do not let an unrelated person inherit ownership.
            ownerId = null
        }

        val facingFaces = faces.filter { isFacing(it, panel) }
        if (facingFaces.isEmpty()) return null

        val candidate = if (!hasOwnerAnchor) {
            facingFaces.maxByOrNull { it.area }
        } else {
            facingFaces
                .filter(::isNearOwnerAnchor)
                .maxByOrNull { it.area }
        } ?: return null

        ownerId = candidate.trackingId
        recordOwnerAnchor(candidate)
        return candidate
    }

    private fun isNearOwnerAnchor(face: PrivacyFace): Boolean {
        if (!hasOwnerAnchor || lastOwnerArea <= 0f) return true
        val distance = hypot(face.centerX - lastOwnerX, face.centerY - lastOwnerY)
        val ratio = face.area / lastOwnerArea
        return distance <= config.reacquireCenterTol &&
            ratio in config.reacquireAreaRatioMin..config.reacquireAreaRatioMax
    }

    private fun recordOwnerAnchor(face: PrivacyFace) {
        hasOwnerAnchor = true
        lastOwnerX = face.centerX
        lastOwnerY = face.centerY
        lastOwnerArea = face.area
    }

    private fun clearOwner() {
        ownerId = null
        hasOwnerAnchor = false
        lastOwnerX = 0.5f
        lastOwnerY = 0.5f
        lastOwnerArea = 0f
    }

    private fun clearPending() {
        pendingHideSince = Long.MIN_VALUE
        pendingHideReason = null
        pendingShowSince = Long.MIN_VALUE
    }

    private fun applyHysteresis(nowMs: Long, raw: PrivacyDecision): PrivacyDecision {
        return when (decision) {
            is PrivacyDecision.Shown -> {
                if (raw is PrivacyDecision.Shown) {
                    pendingHideSince = Long.MIN_VALUE
                    pendingHideReason = null
                    decision
                } else {
                    val reason = (raw as PrivacyDecision.Hidden).reason
                    if (pendingHideSince == Long.MIN_VALUE) {
                        pendingHideSince = nowMs
                    }
                    pendingHideReason = reason
                    if (nowMs - pendingHideSince >= config.hideDelayMs) {
                        decision = PrivacyDecision.Hidden(reason)
                        clearPending()
                    }
                    decision
                }
            }
            is PrivacyDecision.Hidden -> {
                val currentReason = (decision as PrivacyDecision.Hidden).reason
                if (raw is PrivacyDecision.Hidden) {
                    pendingShowSince = Long.MIN_VALUE
                    // Preserve onlooker hold reason while inside the hold window.
                    if (currentReason == HideReason.Onlooker && nowMs < onlookerHoldUntil) {
                        decision = PrivacyDecision.Hidden(HideReason.Onlooker)
                    } else {
                        decision = raw
                    }
                    decision
                } else {
                    if (onlookerHoldUntil != Long.MIN_VALUE && nowMs < onlookerHoldUntil) {
                        pendingShowSince = Long.MIN_VALUE
                        decision = PrivacyDecision.Hidden(HideReason.Onlooker)
                        return decision
                    }
                    if (pendingShowSince == Long.MIN_VALUE) {
                        pendingShowSince = nowMs
                    }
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
}
