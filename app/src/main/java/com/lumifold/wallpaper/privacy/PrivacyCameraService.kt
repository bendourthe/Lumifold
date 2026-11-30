package com.lumifold.wallpaper.privacy

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CaptureRequest
import android.hardware.display.DisplayManager
import kotlin.math.sqrt
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.DisplayMetrics
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Display
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.lumifold.wallpaper.R
import com.lumifold.wallpaper.model.WallpaperRepository as Repo
import com.lumifold.wallpaper.render.FoldOptics
import com.lumifold.wallpaper.ui.MainActivity
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Foreground camera service that runs on-device ML Kit face detection on the active front camera,
 * feeds [PrivacyPolicy], and publishes decisions to [PrivacyState]. No image is ever stored or logged.
 */
class PrivacyCameraService : LifecycleService() {
    private val main = Handler(Looper.getMainLooper())
    private val policy = PrivacyPolicy()
    private val diagnostics by lazy { applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 }
    private val displays by lazy { getSystemService(DisplayManager::class.java) }
    private val powerManager by lazy { getSystemService(PowerManager::class.java) }
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private val sensorManager by lazy { getSystemService(SensorManager::class.java) }
    private val prefs by lazy { Repo.getPrefs(this) }

    @Volatile private var lastMotionMs = 0L
    @Volatile private var steadyShownSinceMs = Long.MIN_VALUE
    private val gyroListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type != Sensor.TYPE_GYROSCOPE || event.values.size < 3) return
            val mag = sqrt(
                event.values[0] * event.values[0] +
                    event.values[1] * event.values[1] +
                    event.values[2] * event.values[2]
            )
            if (mag >= MOTION_RAD_PER_SEC) {
                lastMotionMs = SystemClock.uptimeMillis()
                steadyShownSinceMs = Long.MIN_VALUE
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private var analyzerExecutor: ExecutorService? = null
    private var detector: FaceDetector? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var boundCamera: Camera? = null
    private var cameraStateObserver: androidx.lifecycle.Observer<CameraState>? = null
    private var sawCameraOpen = false
    private var imageAnalysis: ImageAnalysis? = null

    private var foregroundStarted = false
    private var userPaused = false
    private var screenInteractive = true
    private var currentPanel: PrivacyPanel = PrivacyPanel.COVER
    private var currentRotation: Int = Surface.ROTATION_0
    private var panelSwitchedAtMs: Long = 0L
    private var awaitingFirstFrameAfterSwitch = false
    private var retryAttempt = 0
    private var lastAnalyzedMs = 0L
    private var lastThermalPause = false
    private var lastDecisionLogged: PrivacyDecision? = null
    private var lastFrameLogMs = 0L
    private var framesInWindow = 0
    private var latencySumMs = 0L
    private val analyzing = AtomicBoolean(false)
    private var registered = false

    private val retryBindRunnable = Runnable { bindCameraIfReady("retry") }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key != null && key.startsWith("pref_privacy_")) {
            policy.updateConfig(Repo.buildPrivacyConfig(this))
            if (diagnostics) Log.d(TAG, "Updated PrivacyConfig for key=$key")
        }
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId != Display.DEFAULT_DISPLAY) return
            val (panel, rotation) = readDisplayState()
            val panelChanged = panel != currentPanel
            val rotationChanged = rotation != currentRotation
            if (!panelChanged && !rotationChanged) return
            currentPanel = panel
            currentRotation = rotation
            if (panelChanged) {
                val now = SystemClock.uptimeMillis()
                panelSwitchedAtMs = now
                awaitingFirstFrameAfterSwitch = true
                val decision = policy.onPanelSwitch(panel, now)
                Log.i(TAG, "Panel switch -> $panel rotation=$rotation decision=$decision")
                publishSnapshot(decision, FaceSummary(panel = panel, timestampMs = now), now, activePauseReason())
                // Rebind on panel switch so targetRotation and active physical front camera stay synchronized.
                if (shouldCameraRun()) bindCameraIfReady("panelSwitch")
            } else if (rotationChanged) {
                imageAnalysis?.targetRotation = rotation
                if (diagnostics) Log.d(TAG, "Display rotation updated -> $rotation panel=$panel")
            }
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenInteractive = false
                    unbindCamera("screenOff")
                    PrivacyState.markPaused(PauseReason.ScreenOff, SystemClock.uptimeMillis())
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    screenInteractive = powerManager?.isInteractive != false
                    if (shouldCameraRun()) bindCameraIfReady(intent.action ?: "screenOn")
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        analyzerExecutor = Executors.newSingleThreadExecutor()
        detector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_NONE)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
                .setMinFaceSize(0.05f)
                .enableTracking()
                .build()
        )
        policy.updateConfig(Repo.buildPrivacyConfig(this))
        val (panel, rotation) = readDisplayState()
        currentPanel = panel
        currentRotation = rotation
        screenInteractive = powerManager?.isInteractive != false

        ensureNotificationChannel()
        if (!registered) {
            displays?.registerDisplayListener(displayListener, main)
            ContextCompat.registerReceiver(
                this,
                screenReceiver,
                IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_USER_PRESENT)
                },
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            prefs.registerOnSharedPreferenceChangeListener(prefListener)
            sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let { gyro ->
                sensorManager?.registerListener(gyroListener, gyro, SensorManager.SENSOR_DELAY_NORMAL)
            }
            registered = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val action = intent?.action ?: ACTION_START
        when (action) {
            ACTION_STOP -> {
                Log.i(TAG, "Stop requested")
                Repo.setPrivacyEnabled(this, false)
                stopSelfCleanly()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                userPaused = true
                unbindCamera("userPaused")
                val now = SystemClock.uptimeMillis()
                PrivacyState.markPaused(PauseReason.UserPaused, now)
                updateNotification(PauseReason.UserPaused)
                Log.i(TAG, "Paused by user")
                return START_NOT_STICKY
            }
            ACTION_RESUME -> {
                userPaused = false
                if (!ensureForegroundStarted()) return START_NOT_STICKY
                updateNotification(null)
                if (shouldCameraRun()) bindCameraIfReady("userResumed")
                Log.i(TAG, "Resumed by user")
                return START_NOT_STICKY
            }
            else -> {
                userPaused = false
                if (!ensureForegroundStarted()) return START_NOT_STICKY
                updateNotification(null)
                val now = SystemClock.uptimeMillis()
                PrivacyState.update(
                    PrivacySnapshot(
                        running = true,
                        pausedReason = if (screenInteractive) null else PauseReason.ScreenOff,
                        decision = policy.currentDecision,
                        faceSummary = FaceSummary(panel = currentPanel, timestampMs = now),
                        lastUpdatedMs = now
                    )
                )
                if (shouldCameraRun()) bindCameraIfReady("start")
                return START_NOT_STICKY
            }
        }
    }

    /** Called by [com.lumifold.wallpaper.service.FoldAccessibilityService] after biometric unlock. */
    fun notifyUnlockedWindowEvent() {
        main.post {
            screenInteractive = powerManager?.isInteractive != false
            if (shouldCameraRun() && boundCamera == null) {
                bindCameraIfReady("unlockedWindowEvent")
            }
        }
    }

    /** Called by [com.lumifold.wallpaper.service.FoldAccessibilityService] when user taps a dimmed screen. */
    fun onUserTapRestore() {
        main.post {
            val now = SystemClock.uptimeMillis()
            lastMotionMs = now
            steadyShownSinceMs = Long.MIN_VALUE
            policy.onUserTapRestore(now)
            publishSnapshot(PrivacyDecision.Shown, FaceSummary(panel = currentPanel, timestampMs = now), now, activePauseReason())
        }
    }

    private fun ensureForegroundStarted(): Boolean {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "Missing CAMERA permission; stopping service")
            PrivacyController.recordStartFailure("missing_camera_permission")
            stopSelfCleanly()
            return false
        }
        if (foregroundStarted) return true
        return try {
            startForeground(
                NOTIFICATION_ID,
                buildNotification(null),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            )
            foregroundStarted = true
            PrivacyController.clearStartFailure()
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "Foreground camera start refused: ${e.message}")
            PrivacyController.recordStartFailure("background_start_denied")
            stopSelfCleanly()
            false
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Foreground service start not allowed: ${e.message}")
            PrivacyController.recordStartFailure("background_start_denied")
            stopSelfCleanly()
            false
        }
    }

    private fun shouldCameraRun(): Boolean = foregroundStarted && !userPaused && screenInteractive

    @OptIn(ExperimentalCamera2Interop::class)
    private fun bindCameraIfReady(reason: String) {
        main.removeCallbacks(retryBindRunnable)
        if (!shouldCameraRun()) return
        val existing = cameraProvider
        if (existing != null) {
            bindUseCases(existing, reason)
            return
        }
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            runCatching { future.get() }
                .onSuccess { provider ->
                    cameraProvider = provider
                    if (shouldCameraRun()) bindUseCases(provider, reason)
                }
                .onFailure { err ->
                    Log.w(TAG, "CameraProvider unavailable ($reason): ${err.message}")
                    scheduleRetry(PauseReason.CameraInUse)
                }
        }, ContextCompat.getMainExecutor(this))
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun bindUseCases(provider: ProcessCameraProvider, reason: String) {
        val executor = analyzerExecutor ?: return
        val (panel, rotation) = readDisplayState()
        currentPanel = panel
        currentRotation = rotation

        val resolutionSelector = ResolutionSelector.Builder()
            .setResolutionStrategy(
                ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
            )
            .build()

        val analysisBuilder = ImageAnalysis.Builder()
            .setResolutionSelector(resolutionSelector)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setTargetRotation(rotation)

        Camera2Interop.Extender(analysisBuilder)
            .setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(15, 15))

        val analysis = analysisBuilder.build().also {
            it.setAnalyzer(executor, ::analyzeImage)
        }

        try {
            clearCameraStateObserver()
            provider.unbindAll()
            sawCameraOpen = false
            val camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
            boundCamera = camera
            imageAnalysis = analysis
            retryAttempt = 0
            observeCameraState(camera)
            Log.i(TAG, "Camera bound ($reason) panel=$panel rotation=$rotation")
        } catch (e: Exception) {
            Log.w(TAG, "Camera bind failed ($reason): ${e.message}")
            scheduleRetry(PauseReason.CameraInUse)
        }
    }

    private fun clearCameraStateObserver() {
        val prevObs = cameraStateObserver
        if (prevObs != null) {
            boundCamera?.cameraInfo?.cameraState?.removeObserver(prevObs)
            cameraStateObserver = null
        }
    }

    private fun observeCameraState(camera: Camera) {
        val observer = androidx.lifecycle.Observer<CameraState> { state ->
            val err = state.error
            if (err != null) {
                Log.w(TAG, "CameraState error code=${err.code} type=${state.type} cause=${err.cause?.message}")
                val pause = PauseReason.CameraInUse
                PrivacyState.markPaused(pause, SystemClock.uptimeMillis())
                updateNotification(pause)
                // CameraX retries automatically while OPENING; only schedule our own rebind if CLOSED/PENDING_OPEN.
                if (shouldCameraRun() && state.type != CameraState.Type.OPENING) {
                    scheduleRetry(pause)
                }
            } else if (state.type == CameraState.Type.OPEN) {
                sawCameraOpen = true
                retryAttempt = 0
                main.removeCallbacks(retryBindRunnable)
                if (!userPaused && !lastThermalPause) {
                    updateNotification(null)
                }
                if (diagnostics) Log.d(TAG, "CameraState OPEN panel=$currentPanel")
            } else if (state.type == CameraState.Type.CLOSED && sawCameraOpen && shouldCameraRun()) {
                sawCameraOpen = false
                if (diagnostics) Log.d(TAG, "CameraState CLOSED after OPEN; scheduling rebind")
                scheduleRetry(PauseReason.CameraInUse)
            }
        }
        cameraStateObserver = observer
        camera.cameraInfo.cameraState.observe(this, observer)
    }

    private fun scheduleRetry(reason: PauseReason) {
        main.removeCallbacks(retryBindRunnable)
        val delay = PrivacyFaceMapper.retryBackoffMs(retryAttempt++)
        PrivacyState.markPaused(reason, SystemClock.uptimeMillis())
        updateNotification(reason)
        if (shouldCameraRun()) {
            Log.i(TAG, "Scheduling camera rebind in ${delay}ms (attempt=$retryAttempt)")
            main.postDelayed(retryBindRunnable, delay)
        }
    }

    private fun unbindCamera(reason: String) {
        main.removeCallbacks(retryBindRunnable)
        clearCameraStateObserver()
        sawCameraOpen = false
        cameraProvider?.unbindAll()
        boundCamera = null
        imageAnalysis = null
        Log.i(TAG, "Camera closed ($reason)")
    }

    @OptIn(ExperimentalGetImage::class)
    private fun analyzeImage(imageProxy: ImageProxy) {
        val now = SystemClock.uptimeMillis()
        val thermal = PrivacyFaceMapper.thermalProfile(powerManager?.currentThermalStatus ?: 0)
        if (thermal.pauseForThermal) {
            if (!lastThermalPause) {
                lastThermalPause = true
                main.post {
                    PrivacyState.markPaused(PauseReason.Thermal, now)
                    updateNotification(PauseReason.Thermal)
                }
                Log.w(TAG, "Thermal severe: pausing face analysis")
            }
            imageProxy.close()
            return
        }
        if (lastThermalPause) {
            lastThermalPause = false
            main.post { updateNotification(null) }
        }
        // Adaptive FPS: when the phone is still and the owner is clearly facing the screen for
        // >1.5 s, throttle ML Kit inference to ~2 fps (500 ms) to save battery; ramp back to 15 fps
        // immediately on gyroscope motion or when dimming/hiding.
        val adaptiveIntervalMs = if (
            steadyShownSinceMs != Long.MIN_VALUE &&
            now - steadyShownSinceMs >= STEADY_DELAY_MS &&
            now - lastMotionMs >= STEADY_DELAY_MS
        ) {
            ADAPTIVE_LOW_FPS_INTERVAL_MS
        } else {
            0L
        }
        val effectiveIntervalMs = maxOf(thermal.minAnalyzeIntervalMs, adaptiveIntervalMs)
        if (effectiveIntervalMs > 0L && now - lastAnalyzedMs < effectiveIntervalMs) {
            imageProxy.close()
            return
        }
        if (!analyzing.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        val activeDetector = detector
        if (mediaImage == null || activeDetector == null) {
            analyzing.set(false)
            imageProxy.close()
            return
        }

        lastAnalyzedMs = now
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val (uprightW, uprightH) = PrivacyFaceMapper.uprightSize(imageProxy.width, imageProxy.height, rotationDegrees)
        val inputImage = InputImage.fromMediaImage(mediaImage, rotationDegrees)
        val startNs = SystemClock.elapsedRealtimeNanos()

        activeDetector.process(inputImage)
            .addOnSuccessListener { mlFaces ->
                val latencyMs = (SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L
                val mapped = mlFaces.mapNotNull { face ->
                    val box = face.boundingBox
                    PrivacyFaceMapper.toPrivacyFace(
                        left = box.left,
                        top = box.top,
                        right = box.right,
                        bottom = box.bottom,
                        uprightWidth = uprightW,
                        uprightHeight = uprightH,
                        yawDeg = face.headEulerAngleY,
                        pitchDeg = face.headEulerAngleX,
                        trackingId = face.trackingId
                    )
                }
                main.post {
                    if (!shouldCameraRun()) return@post
                    val frameNow = SystemClock.uptimeMillis()
                    if (awaitingFirstFrameAfterSwitch) {
                        awaitingFirstFrameAfterSwitch = false
                        Log.i(
                            TAG,
                            "First analyzed frame after panel switch: ${frameNow - panelSwitchedAtMs}ms (mlkit=${latencyMs}ms panel=$currentPanel rotDeg=$rotationDegrees)"
                        )
                    }
                    val decision = policy.evaluate(frameNow, currentPanel, mapped)
                    if (decision is PrivacyDecision.Shown && mapped.size == 1) {
                        if (steadyShownSinceMs == Long.MIN_VALUE) steadyShownSinceMs = frameNow
                    } else {
                        steadyShownSinceMs = Long.MIN_VALUE
                    }
                    val primary = mapped.maxByOrNull { it.area }
                    val summary = FaceSummary(
                        count = mapped.size,
                        ownerYawDeg = primary?.yawDeg ?: Float.NaN,
                        ownerPitchDeg = primary?.pitchDeg ?: Float.NaN,
                        panel = currentPanel,
                        timestampMs = frameNow
                    )
                    publishSnapshot(decision, summary, frameNow, null)
                    if (decision != lastDecisionLogged) {
                        lastDecisionLogged = decision
                        Log.i(
                            TAG,
                            "Decision=$decision faces=${mapped.size} yaw=${primary?.yawDeg} pitch=${primary?.pitchDeg} area=${primary?.area} latency=${latencyMs}ms panel=$currentPanel"
                        )
                    }
                    framesInWindow++
                    latencySumMs += latencyMs
                    if (diagnostics && frameNow - lastFrameLogMs >= 2000L) {
                        val elapsed = (frameNow - lastFrameLogMs).coerceAtLeast(1L)
                        val fps = if (lastFrameLogMs == 0L) 0f else framesInWindow * 1000f / elapsed
                        val avgLat = if (framesInWindow > 0) latencySumMs / framesInWindow else 0L
                        lastFrameLogMs = frameNow
                        framesInWindow = 0
                        latencySumMs = 0L
                        Log.d(
                            TAG,
                            "Stats panel=$currentPanel rotDeg=$rotationDegrees size=${uprightW}x${uprightH} fps=${"%.1f".format(fps)} avgLatency=${avgLat}ms faces=${mapped.size} yaw=${primary?.yawDeg} pitch=${primary?.pitchDeg} area=${primary?.area} decision=$decision"
                        )
                    }
                }
            }
            .addOnFailureListener { err ->
                if (diagnostics) Log.w(TAG, "ML Kit face detection failed: ${err.message}")
            }
            .addOnCompleteListener {
                analyzing.set(false)
                imageProxy.close()
            }
    }

    private fun publishSnapshot(
        decision: PrivacyDecision,
        summary: FaceSummary,
        nowMs: Long,
        pauseReason: PauseReason?
    ) {
        PrivacyState.update(
            PrivacySnapshot(
                running = true,
                pausedReason = pauseReason,
                decision = decision,
                faceSummary = summary,
                lastUpdatedMs = nowMs
            )
        )
    }

    private fun activePauseReason(): PauseReason? = when {
        userPaused -> PauseReason.UserPaused
        !screenInteractive -> PauseReason.ScreenOff
        lastThermalPause -> PauseReason.Thermal
        else -> null
    }

    @Suppress("DEPRECATION")
    private fun readDisplayState(): Pair<PrivacyPanel, Int> {
        val display = displays?.getDisplay(Display.DEFAULT_DISPLAY)
        if (display == null) return PrivacyPanel.COVER to Surface.ROTATION_0
        val metrics = DisplayMetrics().also(display::getRealMetrics)
        val panel = if (FoldOptics.isInnerDisplay(metrics.widthPixels, metrics.heightPixels)) {
            PrivacyPanel.INNER
        } else {
            PrivacyPanel.COVER
        }
        return panel to display.rotation
    }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.privacy_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.privacy_channel_desc)
            setShowBadge(false)
        }
        notifications?.createNotificationChannel(channel)
    }

    private fun updateNotification(pausedReason: PauseReason?) {
        if (!foregroundStarted) return
        notifications?.notify(NOTIFICATION_ID, buildNotification(pausedReason))
    }

    private fun buildNotification(pausedReason: PauseReason?): Notification {
        val title = when (pausedReason) {
            PauseReason.UserPaused -> getString(R.string.privacy_notif_paused_user)
            PauseReason.CameraInUse -> getString(R.string.privacy_notif_paused_camera)
            PauseReason.Thermal -> getString(R.string.privacy_notif_paused_thermal)
            PauseReason.NoOverlay -> getString(R.string.privacy_notif_paused_overlay)
            else -> getString(R.string.privacy_notif_title)
        }
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val toggleAction = if (pausedReason == PauseReason.UserPaused) ACTION_RESUME else ACTION_PAUSE
        val toggleLabel = if (pausedReason == PauseReason.UserPaused) {
            getString(R.string.privacy_action_resume)
        } else {
            getString(R.string.privacy_action_pause)
        }
        val togglePending = PendingIntent.getService(
            this,
            1,
            Intent(this, PrivacyCameraService::class.java).setAction(toggleAction),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPending = PendingIntent.getService(
            this,
            2,
            Intent(this, PrivacyCameraService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_fold)
            .setContentTitle(title)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(0, toggleLabel, togglePending)
            .addAction(0, getString(R.string.privacy_action_stop), stopPending)
            .build()
    }

    private fun stopSelfCleanly() {
        unbindCamera("stop")
        PrivacyState.markStopped(SystemClock.uptimeMillis())
        if (foregroundStarted) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            foregroundStarted = false
        }
        stopSelf()
    }

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        main.removeCallbacksAndMessages(null)
        unbindCamera("destroy")
        detector?.close()
        detector = null
        analyzerExecutor?.shutdown()
        analyzerExecutor = null
        if (registered) {
            displays?.unregisterDisplayListener(displayListener)
            unregisterReceiver(screenReceiver)
            prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
            sensorManager?.unregisterListener(gyroListener)
            registered = false
        }
        PrivacyState.markStopped(SystemClock.uptimeMillis())
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.lumifold.wallpaper.privacy.START"
        const val ACTION_PAUSE = "com.lumifold.wallpaper.privacy.PAUSE"
        const val ACTION_RESUME = "com.lumifold.wallpaper.privacy.RESUME"
        const val ACTION_STOP = "com.lumifold.wallpaper.privacy.STOP"

        private const val CHANNEL_ID = "lumifold_privacy"
        private const val NOTIFICATION_ID = 4101
        private const val TAG = "LumifoldPrivacy"
        private const val MOTION_RAD_PER_SEC = 0.25f
        private const val STEADY_DELAY_MS = 1500L
        private const val ADAPTIVE_LOW_FPS_INTERVAL_MS = 500L

        @Volatile
        internal var activeInstance: PrivacyCameraService? = null
    }
}
