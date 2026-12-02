package com.lumifold.wallpaper.privacy

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.abs
import kotlin.math.exp

/**
 * Full-screen true-OLED-black overlay owned by [com.lumifold.wallpaper.service.FoldAccessibilityService].
 * Uses [WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY] exclusively (no application-overlay
 * fallback, because Android 12+ blocks pass-through touches above 80% opacity on application overlays).
 *
 * Uses a VSync-driven exponential smoother ([Choreographer]) instead of stop-start ValueAnimators
 * so continuous tilt/face-angle changes glide smoothly at full display refresh rate, and detaches
 * completely whenever settled at clear (`alpha <= 0.004f`) so idle state has zero compositor cost.
 */
class PrivacyShade(
    private val service: AccessibilityService,
    private val onWakeTap: () -> Unit = {}
) {
    private val main = Handler(Looper.getMainLooper())
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val choreographer by lazy { Choreographer.getInstance() }

    private var view: View? = null
    private var targetAlpha = 0f
    private var currentRenderedAlpha = 0f
    private var touchAbsorbing = false
    private var lastFrameNs = 0L
    private var frameScheduled = false
    private var attachErrorLogged = false

    val isAttached: Boolean get() = view != null
    val currentAlpha: Float get() = currentRenderedAlpha

    private val frameCallback = Choreographer.FrameCallback { frameTimeNanos ->
        frameScheduled = false
        stepFrame(frameTimeNanos)
    }

    /** Updates target shade dimness (`0f` clear .. `1f` opaque black), gliding smoothly on VSync. */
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
        val alphaNow = currentRenderedAlpha
        val manager = windowManager ?: return
        runCatching { manager.removeViewImmediate(current) }
        val params = buildLayoutParams(absorbTouches = touchAbsorbing)
        runCatching {
            current.alpha = alphaNow
            manager.addView(current, params)
        }.onFailure { err ->
            view = null
            currentRenderedAlpha = 0f
            touchAbsorbing = false
            handleAttachFailure(err)
        }
    }

    /** Detaches immediately (used on screen off, interrupt, or service destroy). */
    fun detachImmediately() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { detachImmediately() }
            return
        }
        if (frameScheduled) {
            choreographer.removeFrameCallback(frameCallback)
            frameScheduled = false
        }
        targetAlpha = 0f
        currentRenderedAlpha = 0f
        touchAbsorbing = false
        lastFrameNs = 0L
        val existing = view
        view = null
        if (existing != null) {
            runCatching { windowManager?.removeViewImmediate(existing) }
            Log.d(TAG, "Privacy shade detached")
        }
    }

    private fun applyDimLevel(desired: Float, immediate: Boolean) {
        targetAlpha = desired
        if (immediate) {
            if (frameScheduled) {
                choreographer.removeFrameCallback(frameCallback)
                frameScheduled = false
            }
            if (desired <= DETACH_EPSILON) {
                detachImmediately()
            } else {
                val shade = view ?: attach(desired) ?: return
                currentRenderedAlpha = desired
                shade.alpha = desired
                syncTouchAbsorb(desired >= TOUCH_ABSORB_THRESHOLD)
            }
            return
        }

        if (desired < TOUCH_ABSORB_THRESHOLD) {
            // Release touch interception immediately once brightening toward clear.
            syncTouchAbsorb(false)
        }
        if (desired > DETACH_EPSILON && view == null) {
            attach(0f) ?: return
        }
        if (view != null && !frameScheduled) {
            lastFrameNs = 0L
            frameScheduled = true
            choreographer.postFrameCallback(frameCallback)
        }
    }

    private fun stepFrame(frameTimeNanos: Long) {
        val shade = view ?: return
        val dtMs = if (lastFrameNs == 0L) 16f else ((frameTimeNanos - lastFrameNs) / 1_000_000f).coerceIn(1f, 50f)
        lastFrameNs = frameTimeNanos

        // Smooth exponential approach: slightly snappier brightening (42 ms) than darkening (55 ms).
        val tauMs = if (targetAlpha > currentRenderedAlpha) DARKEN_TAU_MS else BRIGHTEN_TAU_MS
        val factor = 1f - exp(-dtMs / tauMs)
        currentRenderedAlpha += (targetAlpha - currentRenderedAlpha) * factor

        if (abs(targetAlpha - currentRenderedAlpha) <= SETTLE_EPSILON) {
            currentRenderedAlpha = targetAlpha
            if (targetAlpha <= DETACH_EPSILON) {
                detachImmediately()
                return
            }
            shade.alpha = currentRenderedAlpha
            syncTouchAbsorb(targetAlpha >= TOUCH_ABSORB_THRESHOLD && currentRenderedAlpha >= TOUCH_ABSORB_THRESHOLD)
            return
        }

        shade.alpha = currentRenderedAlpha.coerceIn(0f, 1f)
        syncTouchAbsorb(targetAlpha >= TOUCH_ABSORB_THRESHOLD && currentRenderedAlpha >= TOUCH_ABSORB_THRESHOLD)
        frameScheduled = true
        choreographer.postFrameCallback(frameCallback)
    }

    private fun syncTouchAbsorb(shouldAbsorb: Boolean) {
        if (shouldAbsorb == touchAbsorbing) return
        val shade = view
        if (shade == null) {
            touchAbsorbing = false
            return
        }
        touchAbsorbing = shouldAbsorb
        runCatching {
            windowManager?.updateViewLayout(shade, buildLayoutParams(absorbTouches = shouldAbsorb))
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attach(initialAlpha: Float): View? {
        val manager = windowManager ?: return null
        val shouldAbsorb = initialAlpha >= TOUCH_ABSORB_THRESHOLD
        val shade = View(service).apply {
            setBackgroundColor(Color.BLACK)
            alpha = initialAlpha
            setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    // Consume the wake tap so underlying buttons are not triggered, then
                    // immediately restore touch pass-through for subsequent taps.
                    syncTouchAbsorb(false)
                    onWakeTap()
                }
                true
            }
        }
        return try {
            manager.addView(shade, buildLayoutParams(absorbTouches = shouldAbsorb))
            view = shade
            currentRenderedAlpha = initialAlpha
            touchAbsorbing = shouldAbsorb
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

    private fun buildLayoutParams(absorbTouches: Boolean): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (!absorbTouches) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            setFitInsetsTypes(0)
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            setTitle(WINDOW_TITLE)
        }
    }

    companion object {
        const val WINDOW_TITLE = "Lumifold privacy"
        private const val TOUCH_ABSORB_THRESHOLD = 0.15f
        private const val DARKEN_TAU_MS = 55f
        private const val BRIGHTEN_TAU_MS = 42f
        private const val SETTLE_EPSILON = 0.002f
        private const val DETACH_EPSILON = 0.004f
        private const val TAG = "LumifoldPrivacy"
    }
}
