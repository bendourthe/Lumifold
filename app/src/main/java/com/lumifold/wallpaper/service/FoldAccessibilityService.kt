package com.lumifold.wallpaper.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.lumifold.wallpaper.model.WallpaperRepository as Repo
import com.lumifold.wallpaper.privacy.HideReason
import com.lumifold.wallpaper.privacy.PrivacyCameraService
import com.lumifold.wallpaper.privacy.PrivacyController
import com.lumifold.wallpaper.privacy.PrivacyDecision
import com.lumifold.wallpaper.privacy.PrivacyMode
import com.lumifold.wallpaper.privacy.PrivacyScope
import com.lumifold.wallpaper.privacy.PrivacyScopeRule
import com.lumifold.wallpaper.privacy.PrivacyShade
import com.lumifold.wallpaper.privacy.PrivacyState
import com.lumifold.wallpaper.privacy.PrivacyTiltPolicy
import com.lumifold.wallpaper.render.FoldOptics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Follows the hinge, holds the cover until Android's panel switch over apps, and dims the
 * unlocked app on screen while folding. It takes no screenshots and reads no app content.
 */
class FoldAccessibilityService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private var glass: FoldGlass? = null
    private var privacyShade: PrivacyShade? = null
    private var privacyScope: CoroutineScope? = null
    private var privacyJob: Job? = null
    private var lastPrivacyInner: Boolean? = null
    private var tapOverrideUntilMs: Long = 0L
    private val tiltPolicy = PrivacyTiltPolicy()
    private var tiltDimLevel: Float = 0f
    private var tiltSensorRegistered = false
    private val sensorManager by lazy { getSystemService(SensorManager::class.java) }
    private val tiltListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type != Sensor.TYPE_GAME_ROTATION_VECTOR) return
            val next = tiltPolicy.onRotationVector(event.values)
            if (abs(next - tiltDimLevel) >= 0.003f || (next == 0f && tiltDimLevel > 0f)) {
                tiltDimLevel = next
                updatePrivacyShade()
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    private var hinge: HingeTracker? = null
    private val motion = FoldMotion()
    private var registered = false
    private val diagnostics by lazy { applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 }
    private var lastRoute: String? = null
    private var lastHingeLog = 0L
    // The wallpaper engine holds the cover only while the wallpaper is visible. This hold covers
    // apps, which hide it, so opening over an app keeps the cover until 90 degrees like Home.
    private var awake: CoverAwakeKeeper? = null
    private var holding = false
    private var touchWatch: View? = null
    private var previousHinge = Float.NaN
    private var closingHinge = false
    private var wasActive = false
    private var overWallpaper = false
    private var lastInner: Boolean? = null
    private val prefs by lazy { Repo.getPrefs(this) }
    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == Repo.KEY_FOLD_EFFECT_ENABLED) updateAwake()
        if (key != null && key.startsWith("pref_privacy_")) {
            val (clearDeg, fullDeg) = Repo.privacyTiltAngles(this)
            tiltPolicy.updateAngles(clearDeg, fullDeg)
            syncTiltSensor()
            updatePrivacyShade()
        }
    }

    private val displays by lazy { getSystemService(DisplayManager::class.java) }
    private val frame = Runnable { render() }
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId != Display.DEFAULT_DISPLAY) return
            updateAwake()
            render()
            updatePrivacyShade()
        }
    }
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (diagnostics) Log.d(TAG, "Screen event=${intent.action}")
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                main.removeCallbacks(frame)
                hinge?.stop()
                motion.reset()
                glass?.hide()
                privacyShade?.detachImmediately()
                tiltPolicy.reset()
                tiltDimLevel = 0f
                syncTiltSensor()
            } else {
                hinge?.start()
                syncTiltSensor()
            }
            updateAwake()
            updatePrivacyShade()
        }
    }

    override fun onServiceConnected() {
        hinge?.stop()
        glass?.hide()
        privacyShade?.detachImmediately()
        privacyShade = PrivacyShade(this, onWakeTap = { handlePrivacyTapRestore() })
        glass = FoldGlass(this, onAttached = { privacyShade?.bringToFrontIfAttached() })
        isOverlayAvailable = true
        privacyJob?.cancel()
        privacyScope?.cancel()
        privacyScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { scope ->
            privacyJob = scope.launch {
                PrivacyState.snapshot.collect {
                    updatePrivacyShade()
                }
            }
        }
        awake?.release()
        awake = CoverAwakeKeeper(this)
        holding = false
        if (!registered) {
            displays?.registerDisplayListener(displayListener, main)
            ContextCompat.registerReceiver(this, screenReceiver, IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }, ContextCompat.RECEIVER_NOT_EXPORTED)
            prefs.registerOnSharedPreferenceChangeListener(prefListener)
            registered = true
        }
        addTouchWatch()
        hinge = HingeTracker(this) {
            val now = SystemClock.uptimeMillis()
            if (diagnostics && now - lastHingeLog >= 100L) {
                lastHingeLog = now
                Log.d(TAG, "Hinge angle=$it uptime=$now")
            }
            if (!it.isNaN() && !previousHinge.isNaN() && abs(it - previousHinge) > 1f) {
                closingHinge = it < previousHinge
            }
            if (!it.isNaN()) previousHinge = it
            motion.sample(it, now)
            updateAwake()
            render()
        }.also { it.start() }
        updateAwake()
        val (clearDeg, fullDeg) = Repo.privacyTiltAngles(this)
        tiltPolicy.updateAngles(clearDeg, fullDeg)
        syncTiltSensor()
        updatePrivacyShade()
        Log.i(TAG, "Accessibility connected; hinge=${hinge?.isAvailable}")
    }

    /** Applies the wallpaper engine's cover-hold rule to whatever unlocked screen is showing. */
    @Suppress("DEPRECATION")
    private fun updateAwake() {
        val keeper = awake ?: return
        val display = displays?.getDisplay(Display.DEFAULT_DISPLAY)
        val unlocked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false
        val inner = display?.let {
            val metrics = DisplayMetrics().also(it::getRealMetrics)
            FoldOptics.isInnerDisplay(metrics.widthPixels, metrics.heightPixels)
        } == true
        // The lock screen shows the wallpaper, whose engine already holds the cover there.
        val hold = CoverAwakeKeeper.shouldHold(
            enabled = Repo.isCoverAwakeEnabled(this),
            visible = unlocked && display?.state == Display.STATE_ON,
            onInnerDisplay = inner,
            isPreview = false,
            interactive = keeper.isInteractive,
            hingeAngle = hinge?.angle?.takeUnless { it.isNaN() } ?: 0f,
            closing = closingHinge
        )
        keeper.update(hold)
        if (diagnostics && hold != holding) Log.d(TAG, "Cover hold=$hold inner=$inner unlocked=$unlocked")
        holding = hold
    }

    /**
     * A transparent 1x1 overlay that receives ACTION_OUTSIDE for every touch on the screen, with
     * no coordinates for other apps. It re-arms the cover hold the way the wallpaper's own touch
     * events do on Home, so the hold never outlasts the user's screen timeout.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun addTouchWatch() {
        if (touchWatch != null) return
        val view = View(this).apply {
            setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                    updateAwake()
                    awake?.onUserActivity()
                    handlePrivacyTapRestore()
                }
                false
            }
        }
        val params = WindowManager.LayoutParams(
            1,
            1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSPARENT
        ).apply {
            // The corner pixel sits inside the rounded display corner, where no app takes touches.
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        runCatching { getSystemService(WindowManager::class.java).addView(view, params) }
            .onSuccess { touchWatch = view }
            .onFailure { Log.w(TAG, "Touch watch unavailable", it) }
    }

    @Suppress("DEPRECATION")
    private fun render() {
        main.removeCallbacks(frame)
        val display = displays?.getDisplay(Display.DEFAULT_DISPLAY)
        val interactive = getSystemService(PowerManager::class.java)?.isInteractive
        val locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked
        if (display == null || display.state != Display.STATE_ON ||
            interactive == false || locked == true) {
            traceRoute("blocked display=${display?.state} interactive=$interactive locked=$locked")
            glass?.hide()
            return
        }
        val metrics = DisplayMetrics().also { display.getRealMetrics(it) }
        val inner = FoldOptics.isInnerDisplay(metrics.widthPixels, metrics.heightPixels)
        val now = SystemClock.uptimeMillis()
        if (inner != lastInner) {
            lastInner = inner
            motion.panelShown(inner, now)
        }
        val active = motion.isActive(now)
        // Over Home the wallpaper draws the effect live, so the overlay stays off. Decided when a fold
        // starts, and only ever corrected toward off: the wallpaper hides for a moment while the
        // panels switch, and an app cannot start showing the wallpaper mid-fold.
        if (active && !wasActive) overWallpaper = FoldWallpaperService.isWallpaperShowing
        else if (active && !overWallpaper && FoldWallpaperService.isWallpaperShowing) overWallpaper = true
        wasActive = active
        // The overlay itself emits window events. It must not be mistaken for a foreground app.
        // On a Home-screen close, let FoldGlass drive the cover-screen reveal above Pixel Launcher
        // so the reveal is not frozen behind Android's wallpaper transition snapshot.
        val coverRevealOverHome = !inner && motion.isRevealing(now)
        val show = Repo.isFoldEffectEnabled(this) && active && (!overWallpaper || coverRevealOverHome)
        traceRoute("panel=${metrics.widthPixels}x${metrics.heightPixels} inner=$inner enabled=${Repo.isFoldEffectEnabled(this)} active=$active wallpaper=$overWallpaper show=$show")
        glass?.update(show, motion.degrees(inner, now), inner, Repo.getOpeningEffect(this), Repo.getIntensity(this))
        if (motion.isActive(now)) main.postDelayed(frame, 16L)
    }

    private fun syncTiltSensor() {
        val interactive = getSystemService(PowerManager::class.java)?.isInteractive != false
        val wantTilt = Repo.isPrivacyEnabled(this) &&
            Repo.getPrivacyMode(this) == PrivacyMode.TILT &&
            interactive
        if (wantTilt && !tiltSensorRegistered) {
            val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            if (sensor != null) {
                tiltPolicy.reset()
                tiltDimLevel = 0f
                sensorManager?.registerListener(tiltListener, sensor, SensorManager.SENSOR_DELAY_GAME)
                tiltSensorRegistered = true
            }
        } else if (!wantTilt && tiltSensorRegistered) {
            sensorManager?.unregisterListener(tiltListener)
            tiltSensorRegistered = false
            tiltPolicy.reset()
            tiltDimLevel = 0f
        }
    }

    /** Tapping anywhere on a dimmed/blacked-out screen restores normal brightness immediately. */
    private fun handlePrivacyTapRestore() {
        if (!Repo.isPrivacyEnabled(this)) return
        val mode = Repo.getPrivacyMode(this)
        if (mode == PrivacyMode.TILT) {
            tiltDimLevel = tiltPolicy.reanchor()
            privacyShade?.setDimLevel(0f)
            return
        }
        val shade = privacyShade
        if (shade != null && shade.currentAlpha > 0.05f) {
            tapOverrideUntilMs = SystemClock.uptimeMillis() + TAP_OVERRIDE_MS
            shade.setDimLevel(0f)
            PrivacyCameraService.activeInstance?.onUserTapRestore()
        }
    }

    @Suppress("DEPRECATION")
    private fun updatePrivacyShade() {
        val shade = privacyShade ?: return
        val display = displays?.getDisplay(Display.DEFAULT_DISPLAY)
        val displayOn = display?.state == Display.STATE_ON
        val interactive = getSystemService(PowerManager::class.java)?.isInteractive != false
        val locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        val inner = display?.let {
            val metrics = DisplayMetrics().also(it::getRealMetrics)
            FoldOptics.isInnerDisplay(metrics.widthPixels, metrics.heightPixels)
        } == true
        val scope = PrivacyScope.fromKey(Repo.getPrivacyScope(this))
        val mode = Repo.getPrivacyMode(this)

        val targetDim = if (mode == PrivacyMode.TILT) {
            val tiltDecision = if (tiltDimLevel <= 0.01f) PrivacyDecision.Shown
                else PrivacyDecision.Dimmed(tiltDimLevel, HideReason.TiltedAway)
            PrivacyScopeRule.targetDimLevel(
                running = Repo.isPrivacyEnabled(this),
                pausedReason = null,
                decision = tiltDecision,
                innerPanel = inner,
                scope = scope,
                keyguardLocked = locked,
                displayOn = displayOn,
                interactive = interactive
            )
        } else {
            val now = SystemClock.uptimeMillis()
            if (now < tapOverrideUntilMs) {
                0f
            } else {
                val snap = PrivacyState.snapshot.value
                PrivacyScopeRule.targetDimLevel(
                    running = snap.running,
                    pausedReason = snap.pausedReason,
                    decision = snap.decision,
                    innerPanel = inner,
                    scope = scope,
                    keyguardLocked = locked,
                    displayOn = displayOn,
                    interactive = interactive
                )
            }
        }
        val prevInner = lastPrivacyInner
        lastPrivacyInner = inner
        if (prevInner != null && prevInner != inner) {
            if (mode == PrivacyMode.TILT) {
                tiltDimLevel = tiltPolicy.reanchor()
                shade.onPanelSwitch(0f)
            } else {
                shade.onPanelSwitch(stayDimLevel = targetDim)
            }
        } else {
            shade.setDimLevel(targetDim)
        }
    }

    override fun onDestroy() {
        isOverlayAvailable = false
        if (tiltSensorRegistered) {
            sensorManager?.unregisterListener(tiltListener)
            tiltSensorRegistered = false
        }
        privacyJob?.cancel()
        privacyJob = null
        privacyScope?.cancel()
        privacyScope = null
        privacyShade?.detachImmediately()
        privacyShade = null
        if (PrivacyState.isRunning) {
            PrivacyController.stop(this)
        }
        hinge?.stop()
        glass?.hide()
        awake?.release()
        touchWatch?.let { view -> runCatching { getSystemService(WindowManager::class.java).removeView(view) } }
        touchWatch = null
        main.removeCallbacksAndMessages(null)
        if (registered) {
            displays?.unregisterDisplayListener(displayListener)
            unregisterReceiver(screenReceiver)
            prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
            registered = false
        }
        super.onDestroy()
    }

    // Unlocking by face or fingerprint sends no USER_PRESENT here, but it changes the visible
    // window. Re-checking only takes a hold released while asleep or locked; it never extends one.
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        updateAwake()
        updatePrivacyShade()
        if (PrivacyState.isRunning) {
            PrivacyCameraService.activeInstance?.notifyUnlockedWindowEvent()
        }
    }

    override fun onInterrupt() {
        glass?.hide()
        privacyShade?.detachImmediately()
    }

    private fun traceRoute(route: String) {
        if (diagnostics && route != lastRoute) {
            lastRoute = route
            Log.d(TAG, "Route $route")
        }
    }

    companion object {
        @Volatile internal var isOverlayAvailable: Boolean = false

        private const val TAP_OVERRIDE_MS = 5000L
        private const val TAG = "LumifoldGlass"
    }
}
