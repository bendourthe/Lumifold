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

/**
 * Full-screen true-OLED-black overlay owned by [com.lumifold.wallpaper.service.FoldAccessibilityService].
 * Uses [WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY] exclusively (no application-overlay
 * fallback, because Android 12+ blocks pass-through touches above 80% opacity on application overlays).
 * Attached only while hidden or fading so an idle shown state has zero compositor cost.
 */
class PrivacyShade(private val service: AccessibilityService) {
    private val main = Handler(Looper.getMainLooper())
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private var view: View? = null
    private var animator: ValueAnimator? = null
    private var targetHidden = false
    private var attachErrorLogged = false

    val isAttached: Boolean get() = view != null

    /** Updates target shade visibility, smoothly reversing mid-fade if needed. */
    fun setHidden(hidden: Boolean) {
        if (Looper.myLooper() == Looper.getMainLooper()) applyHidden(hidden, immediate = false)
        else main.post { applyHidden(hidden, immediate = false) }
    }

    /**
     * Handles a panel switch: detaches from the outgoing panel and, when [stayHiddenImmediately] is
     * true, re-attaches at full black on the incoming panel so content never flashes during rebind.
     */
    fun onPanelSwitch(stayHiddenImmediately: Boolean) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            detachImmediately()
            if (stayHiddenImmediately) applyHidden(true, immediate = true)
        } else {
            main.post {
                detachImmediately()
                if (stayHiddenImmediately) applyHidden(true, immediate = true)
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
        val currentAlpha = current.alpha
        val manager = windowManager ?: return
        runCatching { manager.removeViewImmediate(current) }
        val params = buildLayoutParams()
        runCatching {
            current.alpha = currentAlpha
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
        targetHidden = false
        val existing = view
        view = null
        if (existing != null) {
            runCatching { windowManager?.removeViewImmediate(existing) }
            Log.d(TAG, "Privacy shade detached")
        }
    }

    private fun applyHidden(hidden: Boolean, immediate: Boolean) {
        if (hidden == targetHidden && (hidden == (view != null))) return
        targetHidden = hidden
        animator?.cancel()
        animator = null

        if (hidden) {
            val shade = view ?: attach(initialAlpha = if (immediate) 1f else 0f) ?: return
            if (immediate || shade.alpha >= 0.99f) {
                shade.alpha = 1f
                return
            }
            val startAlpha = shade.alpha
            val remainingMs = ((1f - startAlpha) * FADE_TO_BLACK_MS).toLong().coerceAtLeast(16L)
            animator = ValueAnimator.ofFloat(startAlpha, 1f).apply {
                duration = remainingMs
                addUpdateListener { shade.alpha = it.animatedValue as Float }
                start()
            }
        } else {
            val shade = view ?: return
            if (immediate || shade.alpha <= 0.01f) {
                detachImmediately()
                return
            }
            val startAlpha = shade.alpha
            val remainingMs = (startAlpha * FADE_TO_CLEAR_MS).toLong().coerceAtLeast(16L)
            animator = ValueAnimator.ofFloat(startAlpha, 0f).apply {
                duration = remainingMs
                addUpdateListener { shade.alpha = it.animatedValue as Float }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        if (!targetHidden && view === shade) {
                            detachImmediately()
                        }
                    }
                })
                start()
            }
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
        const val FADE_TO_BLACK_MS = 120L
        const val FADE_TO_CLEAR_MS = 180L
        private const val TAG = "LumifoldPrivacy"
    }
}
