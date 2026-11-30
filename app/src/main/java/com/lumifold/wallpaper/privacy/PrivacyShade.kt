package com.lumifold.wallpaper.privacy

import android.accessibilityservice.AccessibilityService
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlin.math.abs

/**
 * Full-screen true-OLED-black overlay owned by [com.lumifold.wallpaper.service.FoldAccessibilityService].
 * Uses [WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY] exclusively (no application-overlay
 * fallback, because Android 12+ blocks pass-through touches above 80% opacity on application overlays).
 * Supports continuous proportional dim levels (`0f..1f`) like a physical privacy film, and stays
 * detached whenever `alpha <= 0.01f` so an idle clear screen has zero compositor cost.
 */
class PrivacyShade(private val service: AccessibilityService) {
    private val main = Handler(Looper.getMainLooper())
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private var view: View? = null
    private var animator: ValueAnimator? = null
    private var targetAlpha = 0f
    private var attachErrorLogged = false

    val isAttached: Boolean get() = view != null
    val currentAlpha: Float get() = view?.alpha ?: 0f

    /** Updates target shade dimness (`0f` clear .. `1f` opaque black), gliding smoothly from current alpha. */
    fun setDimLevel(level: Float) {
        val clamped = level.coerceIn(0f, 1f)
        if (Looper.myLooper() == Looper.getMainLooper()) applyDimLevel(clamped, immediate = false)
        else main.post { applyDimLevel(clamped, immediate = false) }
    }

    /** Convenience wrapper for binary hide/show callers. */
    fun setHidden(hidden: Boolean) = setDimLevel(if (hidden) 1f else 0f)

    /**
     * Handles a panel switch: detaches from the outgoing panel and, when [stayDimLevel] > 0.01f,
     * re-attaches immediately at [stayDimLevel] on the incoming panel so content never flashes.
     */
    fun onPanelSwitch(stayDimLevel: Float) {
        val clamped = stayDimLevel.coerceIn(0f, 1f)
        if (Looper.myLooper() == Looper.getMainLooper()) {
            detachImmediately()
            if (clamped > 0.01f) applyDimLevel(clamped, immediate = true)
        } else {
            main.post {
                detachImmediately()
                if (clamped > 0.01f) applyDimLevel(clamped, immediate = true)
            }
        }
    }

    /** Re-attaches above [com.lumifold.wallpaper.service.FoldGlass] whenever the fold overlay attaches. */
    fun bringToFrontIfAttached() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { bringToFrontIfAttached() }
            return
        }
        val current = view ?: return
        val alphaNow = current.alpha
        val manager = windowManager ?: return
        runCatching { manager.removeViewImmediate(current) }
        val params = buildLayoutParams()
        runCatching {
            current.alpha = alphaNow
            manager.addView(current, params)
        }.onFailure { err ->
            view = null
            handleAttachFailure(err)
        }
    }

    /** Detaches immediately (used on screen off, interrupt, or service destroy). */
    fun detachImmediately() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { detachImmediately() }
            return
        }
        animator?.cancel()
        animator = null
        targetAlpha = 0f
        val existing = view
        view = null
        if (existing != null) {
            runCatching { windowManager?.removeViewImmediate(existing) }
            Log.d(TAG, "Privacy shade detached")
        }
    }

    private fun applyDimLevel(desired: Float, immediate: Boolean) {
        if (abs(desired - targetAlpha) < 0.015f && ((desired > 0.01f) == (view != null))) return
        targetAlpha = desired
        animator?.cancel()
        animator = null

        if (desired <= 0.01f) {
            val shade = view ?: return
            if (immediate || shade.alpha <= 0.01f) {
                detachImmediately()
                return
            }
            val startAlpha = shade.alpha
            val durationMs = (startAlpha * FADE_TO_CLEAR_MS).toLong().coerceAtLeast(32L)
            animator = ValueAnimator.ofFloat(startAlpha, 0f).apply {
                duration = durationMs
                addUpdateListener { shade.alpha = it.animatedValue as Float }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        if (targetAlpha <= 0.01f && view === shade) {
                            detachImmediately()
                        }
                    }
                })
                start()
            }
            return
        }

        val shade = view ?: attach(initialAlpha = if (immediate) desired else 0f) ?: return
        if (immediate || abs(shade.alpha - desired) < 0.015f) {
            shade.alpha = desired
            return
        }
        val startAlpha = shade.alpha
        val baseDuration = if (desired > startAlpha) FADE_TO_BLACK_MS else FADE_TO_CLEAR_MS
        val durationMs = (abs(desired - startAlpha) * baseDuration).toLong().coerceIn(48L, baseDuration)
        animator = ValueAnimator.ofFloat(startAlpha, desired).apply {
            duration = durationMs
            addUpdateListener { shade.alpha = it.animatedValue as Float }
            start()
        }
    }

    private fun attach(initialAlpha: Float): View? {
        val manager = windowManager ?: return null
        val shade = View(service).apply {
            setBackgroundColor(Color.BLACK)
            alpha = initialAlpha
        }
        return try {
            manager.addView(shade, buildLayoutParams())
            view = shade
            attachErrorLogged = false
            Log.d(TAG, "Privacy shade attached alpha=$initialAlpha")
            shade
        } catch (err: Throwable) {
            handleAttachFailure(err)
            null
        }
    }

    private fun handleAttachFailure(err: Throwable) {
        if (!attachErrorLogged) {
            attachErrorLogged = true
            Log.w(TAG, "Privacy shade unavailable: ${err.message}")
        }
        PrivacyState.markPaused(PauseReason.NoOverlay, SystemClock.uptimeMillis())
    }

    private fun buildLayoutParams(): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            setFitInsetsTypes(0)
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            setTitle(WINDOW_TITLE)
        }

    companion object {
        const val WINDOW_TITLE = "Lumifold privacy"
        const val FADE_TO_BLACK_MS = 140L
        const val FADE_TO_CLEAR_MS = 180L
        private const val TAG = "LumifoldPrivacy"
    }
}
