package com.lumifold.wallpaper.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import com.lumifold.wallpaper.privacy.CalibrationResult
import com.lumifold.wallpaper.privacy.PrivacyCalibration
import com.lumifold.wallpaper.privacy.PrivacyController
import com.lumifold.wallpaper.privacy.PrivacyMode
import com.lumifold.wallpaper.privacy.PrivacyPanel
import com.lumifold.wallpaper.privacy.PrivacyScope
import com.lumifold.wallpaper.privacy.PrivacyStartResult
import com.lumifold.wallpaper.privacy.PrivacyState
import com.lumifold.wallpaper.privacy.PrivacyStatusMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.lumifold.wallpaper.R
import com.lumifold.wallpaper.model.OpeningEffect
import com.lumifold.wallpaper.model.WallpaperCategory
import com.lumifold.wallpaper.model.WallpaperItem
import com.lumifold.wallpaper.model.WallpaperRepository
import com.lumifold.wallpaper.model.WallpaperSource
import android.graphics.Shader
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.lumifold.wallpaper.render.ShaderSnapshots
import com.lumifold.wallpaper.render.SurfaceSpec
import com.lumifold.wallpaper.render.WallpaperShader
import com.lumifold.wallpaper.render.VideoPreviewSlots
import com.lumifold.wallpaper.service.FoldWallpaperService
import com.lumifold.wallpaper.service.FoldAccessibilityService
import com.lumifold.wallpaper.service.PrivacyScreenTileService
import com.lumifold.wallpaper.service.MotionPolicy
import com.lumifold.wallpaper.service.VideoCache
import androidx.compose.ui.draw.alpha
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.roundToInt

internal const val COVER_AWAKE_HANDOFF = 90f
internal const val STOCK_HANDOFF = 8f

@Composable
fun LumifoldScreen(
    hingeAngle: FloatState,
    hasHingeSensor: Boolean,
    wallpaperActive: Boolean,
    refreshKey: Int,
    onOpenPicker: () -> Unit
) {
    val context = LocalContext.current
    var activeId by rememberSaveable { mutableStateOf(WallpaperRepository.getActiveWallpaper(context).id) }
    var effect by remember { mutableStateOf(WallpaperRepository.getOpeningEffect(context)) }
    var intensity by remember { mutableFloatStateOf(WallpaperRepository.getIntensity(context)) }
    // Re-read on resume: the Quick Settings tiles can change these while the app is away.
    var motion by remember(refreshKey) { mutableStateOf(WallpaperRepository.isDynamicMotionEnabled(context)) }
    var foldEffect by remember(refreshKey) { mutableStateOf(WallpaperRepository.isFoldEffectEnabled(context)) }
    var symmetricInner by remember { mutableStateOf(WallpaperRepository.isSymmetricInner(context)) }
    var fullSwipe by remember { mutableStateOf(WallpaperRepository.isFullSwipe(context)) }
    var pauseOnSaver by remember { mutableStateOf(WallpaperRepository.isPauseOnSaver(context)) }
    val pause = remember(refreshKey, pauseOnSaver) { MotionPolicy.currentPause(context) }
    val privacySnapshot by PrivacyState.snapshot.collectAsState()
    var privacyMode by remember(refreshKey) { mutableStateOf(WallpaperRepository.getPrivacyMode(context)) }
    var privacyEnabledPref by remember(refreshKey) { mutableStateOf(WallpaperRepository.isPrivacyEnabled(context)) }
    var showPrivacyFirstUse by rememberSaveable { mutableStateOf(false) }
    var privacyPermissionDenied by remember { mutableStateOf(false) }
    var privacyNoNotifNotice by remember { mutableStateOf(false) }
    val privacyStatus = remember(refreshKey, privacySnapshot, privacyMode, privacyEnabledPref) {
        PrivacyController.currentStatus(context)
    }
    val privacyChecked = remember(refreshKey, privacySnapshot, privacyMode, privacyEnabledPref) {
        PrivacyController.isActive(context)
    }
    val privacyPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val cameraGranted = grants[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val notifGranted = grants[Manifest.permission.POST_NOTIFICATIONS] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        privacyPermissionDenied = !cameraGranted
        privacyNoNotifNotice = cameraGranted && !notifGranted
        if (cameraGranted) {
            when (val res = PrivacyController.start(context, PrivacyMode.CAMERA)) {
                is PrivacyStartResult.Started -> {
                    privacyMode = PrivacyMode.CAMERA
                    privacyEnabledPref = true
                }
                is PrivacyStartResult.Refused -> {
                    val msg = when (res.reason) {
                        PrivacyStatusMessage.NEEDS_ACCESSIBILITY_SERVICE -> "Enable Lumifold accessibility in Android Settings first."
                        PrivacyStatusMessage.OPEN_APP_TO_START -> "Open Lumifold to start Privacy screen."
                        else -> "Camera permission is required for Camera mode."
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    val startPrivacyFlow: (PrivacyMode) -> Unit = { targetMode ->
        privacyMode = targetMode
        WallpaperRepository.setPrivacyMode(context, targetMode)
        if (targetMode == PrivacyMode.TILT) {
            privacyPermissionDenied = false
            privacyNoNotifNotice = false
            when (val res = PrivacyController.start(context, PrivacyMode.TILT)) {
                is PrivacyStartResult.Started -> privacyEnabledPref = true
                is PrivacyStartResult.Refused -> {
                    Toast.makeText(context, "Enable Lumifold accessibility in Android Settings first.", Toast.LENGTH_LONG).show()
                }
            }
        } else {
            val hasCamera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            val hasNotif = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (!hasCamera || !hasNotif) {
                val toRequest = buildList {
                    if (!hasCamera) add(Manifest.permission.CAMERA)
                    if (!hasNotif) add(Manifest.permission.POST_NOTIFICATIONS)
                }.toTypedArray()
                privacyPermissionLauncher.launch(toRequest)
            } else {
                privacyPermissionDenied = false
                when (val res = PrivacyController.start(context, PrivacyMode.CAMERA)) {
                    is PrivacyStartResult.Started -> privacyEnabledPref = true
                    is PrivacyStartResult.Refused -> {
                        val msg = when (res.reason) {
                            PrivacyStatusMessage.NEEDS_ACCESSIBILITY_SERVICE -> "Enable Lumifold accessibility in Android Settings first."
                            PrivacyStatusMessage.OPEN_APP_TO_START -> "Open Lumifold to start Privacy screen."
                            else -> "Camera permission is required for Camera mode."
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }
    if (showPrivacyFirstUse) {
        PrivacyFirstUseDialog(
            onDismiss = { showPrivacyFirstUse = false },
            onSelectMode = { chosen ->
                WallpaperRepository.setPrivacyFirstUseSeen(context)
                showPrivacyFirstUse = false
                startPrivacyFlow(chosen)
            }
        )
    }
    val gridState = rememberLazyGridState()
    LaunchedEffect(gridState.isScrollInProgress) {
        VideoPreviewSlots.setScrolling(gridState.isScrollInProgress)
    }
    DisposableEffect(gridState) {
        onDispose { VideoPreviewSlots.setScrolling(false) }
    }
    var category by rememberSaveable { mutableStateOf<WallpaperCategory?>(null) }
    var liveOnly by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showWatchFace by rememberSaveable { mutableStateOf(false) }
    var setupSeen by remember { mutableStateOf(WallpaperRepository.isOverAppsSetupSeen(context)) }
    val access = rememberOverAppsAccess()
    if (!setupSeen && !(access.overlay && access.accessibility)) {
        OverAppsSetupDialog(access) {
            WallpaperRepository.setOverAppsSetupSeen(context)
            setupSeen = true
        }
    }
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var lastDetailId by remember { mutableStateOf<String?>(null) }
    var backProgress by remember { mutableFloatStateOf(0f) }

    val measured = remember(refreshKey) {
        WallpaperRepository.getMeasuredOpenSwitch(context) to WallpaperRepository.getMeasuredCloseSwitch(context)
    }
    val active = WallpaperRepository.resolveWallpaper(activeId)
    val items = WallpaperRepository.getWallpapersByCategory(category, liveOnly)
    // The cover hold is built in whenever the fold effect is on.
    val handoff = if (foldEffect) COVER_AWAKE_HANDOFF else STOCK_HANDOFF
    if (detailId != null) lastDetailId = detailId

    PredictiveBackHandler(enabled = detailId != null || showSettings || showWatchFace) { events: Flow<BackEventCompat> ->
        try {
            events.collect { backProgress = it.progress }
            when {
                detailId != null -> detailId = null
                showWatchFace -> showWatchFace = false
                else -> showSettings = false
            }
        } catch (e: CancellationException) {
            backProgress = 0f
        }
    }
    LaunchedEffect(detailId) { if (detailId == null) backProgress = 0f }
    var previewPrivacyTab by rememberSaveable { mutableStateOf(false) }
    val preview: @Composable (Modifier) -> Unit = { modifier ->
        PreviewCard(
            modifier = modifier,
            item = active,
            effect = effect,
            intensity = intensity,
            motion = motion,
            foldEffect = foldEffect,
            visible = detailId == null,
            privacyTab = previewPrivacyTab,
            onPrivacyTab = { previewPrivacyTab = it }
        )
    }

    val quickToggles: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickToggles(
                foldEffect = foldEffect,
                onFoldEffect = {
                    foldEffect = it
                    WallpaperRepository.setFoldEffectEnabled(context, it)
                },
                motion = motion,
                onMotion = {
                    motion = it
                    WallpaperRepository.setDynamicMotionEnabled(context, it)
                },
                pause = pause,
                fullSwipe = fullSwipe,
                onFullSwipe = {
                    fullSwipe = it
                    WallpaperRepository.setFullSwipe(context, it)
                },
                privacyChecked = privacyChecked,
                privacyStatus = privacyStatus,
                privacyPermissionDenied = privacyPermissionDenied,
                privacyNoNotifNotice = privacyNoNotifNotice,
                onPrivacyToggle = { enable ->
                    if (!enable) {
                        PrivacyController.stop(context)
                        privacyEnabledPref = false
                    } else if (!WallpaperRepository.isPrivacyFirstUseSeen(context)) {
                        showPrivacyFirstUse = true
                    } else {
                        startPrivacyFlow(privacyMode)
                    }
                },
                onShowPrivacyGuide = { showPrivacyFirstUse = true },
                onOpenAppSettings = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                },
                onOpenAccessibility = { openAccessibilitySettings(context) }
            )
        }
    }

    val controls: LazyGridScope.(effectColumns: Int) -> Unit = { effectColumns ->
        fullSpan {
            SectionTitle(
                "Opening effect",
                if (foldEffect) "${OpeningEffect.entries.size} effects, driven by the real hinge angle on both screens"
                else "Fold effect is off. The wallpaper shows without any opening effect."
            )
        }
        fullSpan {
            Box(Modifier.alpha(if (foldEffect) 1f else 0.4f)) {
                EffectGrid(effect, effectColumns) {
                    effect = it
                    WallpaperRepository.setOpeningEffect(context, it)
                    if (!foldEffect) {
                        foldEffect = true
                        WallpaperRepository.setFoldEffectEnabled(context, true)
                    }
                }
            }
        }
        fullSpan {
            SectionTitle("Wallpapers", "${items.size} designs. Tap one to preview it.")
        }
        fullSpan {
            CategoryChips(category) { category = it }
        }
        fullSpan {
            KindChips(liveOnly) { liveOnly = it }
        }
        items(items, key = { it.id }) { item ->
            WallpaperTile(item = item, selected = item.id == activeId, onClick = { detailId = item.id })
        }
        fullSpan { Spacer(Modifier.height(8.dp)) }
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val wide = maxWidth >= 720.dp
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.weight(0.46f).fillMaxHeight().padding(start = 20.dp, top = 12.dp, bottom = 16.dp)
                    ) {
                        Header(onWatchFace = { showWatchFace = true }, onSettings = { showSettings = true })
                        Spacer(Modifier.height(12.dp))
                        quickToggles()
                        Spacer(Modifier.height(12.dp))
                        preview(Modifier.weight(1f).fillMaxWidth())
                        Spacer(Modifier.height(16.dp))
                        ApplyBar(wallpaperActive, onOpenPicker)
                    }
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(150.dp),
                        modifier = Modifier.weight(0.54f).fillMaxHeight(),
                        contentPadding = PaddingValues(20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) { controls(4) }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(150.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        fullSpan { Header(onWatchFace = { showWatchFace = true }, onSettings = { showSettings = true }) }
                        fullSpan { quickToggles() }
                        fullSpan { preview(Modifier.fillMaxWidth().height(460.dp)) }
                        controls(3)
                    }
                    ApplyBar(wallpaperActive, onOpenPicker, Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                }
            }

            AnimatedVisibility(
                visible = showSettings && detailId == null,
                enter = slideInHorizontally { it / 3 } + fadeIn(),
                exit = slideOutHorizontally { it / 3 } + fadeOut()
            ) {
                SettingsPage(
                    onBack = { showSettings = false },
                    effect = effect,
                    intensity = intensity,
                    onIntensity = { intensity = it },
                    onIntensityDone = { WallpaperRepository.setIntensity(context, intensity) },
                    hingeAngle = hingeAngle,
                    hasHingeSensor = hasHingeSensor,
                    measuredOpen = measured.first,
                    measuredClose = measured.second,
                    pauseOnSaver = pauseOnSaver,
                    onPauseOnSaver = {
                        pauseOnSaver = it
                        WallpaperRepository.setPauseOnSaver(context, it)
                    },
                    fullSwipe = fullSwipe,
                    symmetricInner = symmetricInner,
                    onSymmetricInner = {
                        symmetricInner = it
                        WallpaperRepository.setSymmetricInner(context, it)
                    }
                )
            }

            AnimatedVisibility(
                visible = showWatchFace && detailId == null,
                enter = slideInHorizontally { it / 3 } + fadeIn(),
                exit = slideOutHorizontally { it / 3 } + fadeOut()
            ) {
                WatchFacePage(
                    onClose = { showWatchFace = false },
                    onOpenRelease = {
                        val intent = Intent(Intent.ACTION_VIEW, WATCH_FACE_RELEASE.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { context.startActivity(intent) }
                    }
                )
            }

            AnimatedVisibility(
                visible = detailId != null,
                enter = slideInHorizontally { it / 3 } + fadeIn(),
                exit = slideOutHorizontally { it / 3 } + fadeOut()
            ) {
                val item = WallpaperRepository.resolveWallpaper(lastDetailId)
                WallpaperDetailScreen(
                    item = item,
                    initialMotion = motion,
                    effect = effect,
                    intensity = intensity,
                    foldEffect = foldEffect,
                    hingeAngle = hingeAngle,
                    isApplied = wallpaperActive && item.id == activeId,
                    backProgress = backProgress,
                    onBack = { detailId = null },
                    onApply = { dynamic ->
                        WallpaperRepository.setActiveWallpaper(context, item.id)
                        WallpaperRepository.setDynamicMotionEnabled(context, dynamic)
                        activeId = item.id
                        motion = dynamic
                        detailId = null
                        if (wallpaperActive) {
                            Toast.makeText(context, "${item.title} applied", Toast.LENGTH_SHORT).show()
                        } else {
                            onOpenPicker()
                        }
                    }
                )
            }
        }
    }
}

private fun LazyGridScope.fullSpan(content: @Composable () -> Unit) {
    item(span = { GridItemSpan(maxLineSpan) }) { content() }
}

@Composable
private fun Header(onWatchFace: () -> Unit, onSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Image(
            painter = painterResource(R.drawable.app_icon_art),
            contentDescription = null,
            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(13.dp))
        )
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 12.dp)) {
            Text("Lumifold", style = MaterialTheme.typography.titleLarge)
            Text(
                "Hinge-driven wallpapers for foldables",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(
            onClick = onWatchFace,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                painterResource(R.drawable.ic_watch),
                contentDescription = "Watch face",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(26.dp)
            )
        }
        IconButton(
            onClick = onSettings,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                painterResource(R.drawable.ic_settings_gear),
                contentDescription = "Advanced settings",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

/**
 * The opening model, playing the selected effect open and closed.
 */
@Composable
private fun PreviewCard(
    modifier: Modifier,
    item: WallpaperItem,
    effect: OpeningEffect,
    intensity: Float,
    motion: Boolean,
    foldEffect: Boolean,
    visible: Boolean,
    privacyTab: Boolean,
    onPrivacyTab: (Boolean) -> Unit
) {
    var privacyOpen by remember { mutableStateOf(false) }
    var privacyAngleDeg by remember { mutableFloatStateOf(0f) }
    var privacyDim by remember { mutableFloatStateOf(0f) }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(Brush.radialGradient(listOf(Color(0xFF1A2036), Color(0xFF0C0E14)), radius = 900f))
        ) {
            // Non-overlapping top tab switcher.
            Box(
                Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xAA10131C),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    Row(Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        PreviewTabChip("Fold effect", selected = !privacyTab) { onPrivacyTab(false) }
                        PreviewTabChip("Privacy screen", selected = privacyTab) { onPrivacyTab(true) }
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    factory = { ctx ->
                        FoldPreviewView(ctx).apply {
                            flat = false
                            handleTouches = false
                            privacyDemo = privacyTab
                            onPrivacyStateChanged = { open, deg, dim ->
                                privacyOpen = open
                                privacyAngleDeg = deg
                                privacyDim = dim
                            }
                            setAutoPlay(true)
                        }
                    },
                    update = { view ->
                        view.flat = false
                        view.handleTouches = false
                        view.privacyDemo = privacyTab
                        view.onPrivacyStateChanged = { open, deg, dim ->
                            privacyOpen = open
                            privacyAngleDeg = deg
                            privacyDim = dim
                        }
                        if (!view.isAutoPlaying) view.setAutoPlay(true)
                        view.setWallpaper(item)
                        view.setEffect(effect, intensity, motion, foldEffect)
                        view.visibility = if (visible) android.view.View.VISIBLE else android.view.View.INVISIBLE
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (privacyTab) {
                val panelLabel = if (privacyOpen) "Open" else "Folded"
                val stateLabel = when {
                    privacyDim <= 0.02f -> "Clear"
                    privacyDim < 0.80f -> "Dimming"
                    else -> "Private"
                }
                Column(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xAA10131C),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        Text(
                            "$panelLabel \u00B7 ${privacyAngleDeg.roundToInt()}\u00B0 \u00B7 $stateLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        "Touching the screen wakes it up and resets the baseline position.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewTabChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        modifier = Modifier.clip(CircleShape).clickable(onClick = onClick)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else Color.White.copy(alpha = 0.78f),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun AngleReadout(angle: FloatState, handoff: Float, modifier: Modifier) {
    val a = angle.floatValue
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            phaseLabel(a, handoff),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text("${a.roundToInt()}\u00B0", style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun AngleSlider(angle: FloatState, onScrub: (Float) -> Unit, modifier: Modifier) {
    Slider(
        value = angle.floatValue,
        onValueChange = onScrub,
        valueRange = 0f..180f,
        modifier = modifier,
        colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest)
    )
}

internal fun phaseLabel(angle: Float, handoff: Float): String = when {
    angle < 1f -> "Closed \u00B7 cover display"
    angle < handoff -> "Opening \u00B7 cover display"
    angle < 179f -> "Opening \u00B7 inner display"
    else -> "Open \u00B7 inner display"
}

@Composable
private fun SettingsPage(
    onBack: () -> Unit,
    effect: OpeningEffect,
    intensity: Float,
    onIntensity: (Float) -> Unit,
    onIntensityDone: () -> Unit,
    hingeAngle: FloatState,
    hasHingeSensor: Boolean,
    measuredOpen: Float,
    measuredClose: Float,
    pauseOnSaver: Boolean,
    onPauseOnSaver: (Boolean) -> Unit,
    fullSwipe: Boolean,
    symmetricInner: Boolean,
    onSymmetricInner: (Boolean) -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            PageTopBar("Advanced settings", onBack)
            TuningCard(
                effect, intensity, onIntensity, onIntensityDone,
                hingeAngle, hasHingeSensor, measuredOpen, measuredClose,
                pauseOnSaver, onPauseOnSaver,
                fullSwipe, symmetricInner, onSymmetricInner
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PageTopBar(title: String, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
            Icon(
                painterResource(R.drawable.ic_close),
                contentDescription = "Close",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun WatchFacePage(onClose: () -> Unit, onOpenRelease: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            PageTopBar("Watch face", onClose)
            Text(
                "Lumifold Flow for Pixel Watch, shared as an APK on GitHub.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            WatchFaceCard(onOpenRelease)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Column(Modifier.padding(top = 18.dp, bottom = 2.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EffectGrid(selected: OpeningEffect, columns: Int, onSelect: (OpeningEffect) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val all = OpeningEffect.entries
    val featured = all.take(OpeningEffect.FEATURED_COUNT)
    val visible = when {
        expanded -> all
        selected in featured -> featured
        else -> featured.dropLast(1) + selected
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        visible.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { e ->
                    EffectTile(e, e == selected, Modifier.weight(1f)) { onSelect(e) }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        OutlinedButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
            Text(if (expanded) "Show fewer effects" else "Show all ${all.size} effects")
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(selected.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Text(selected.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private val EFFECT_SAMPLE: WallpaperItem by lazy { WallpaperRepository.resolveWallpaper("duo_ribbons") }
private const val EFFECT_SAMPLE_ANGLE = 125f

/** Fine dark lines on white make blur and shading easy to compare across strengths. */
private val STRENGTH_SAMPLE: WallpaperItem by lazy { WallpaperRepository.resolveWallpaper("contour_ink") }
private const val STRENGTH_SAMPLE_ANGLE = 55f

/**
 * Shows a shader rendered once into a cached bitmap at this composable's pixel size. The shader is
 * compiled and rendered on [ShaderSnapshots.dispatcher], never on the main thread.
 */
@Composable
private fun ShaderImage(key: String, modifier: Modifier, shader: (width: Int, height: Int) -> Shader) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    val sizedKey = "$key@${size.width}x${size.height}"
    // Not keyed, so the previous image stays up until the image for a new size is ready.
    var bitmap by remember { mutableStateOf(ShaderSnapshots.cached(sizedKey)?.asImageBitmap()) }
    LaunchedEffect(sizedKey) {
        val cached = ShaderSnapshots.cached(sizedKey)
        if (cached != null) {
            bitmap = cached.asImageBitmap()
        } else if (size.width > 0 && size.height > 0) {
            bitmap = withContext(ShaderSnapshots.dispatcher) {
                ShaderSnapshots.getOrRender(sizedKey, size.width, size.height) { shader(size.width, size.height) }
            }.asImageBitmap()
        }
    }
    Box(modifier.onSizeChanged { size = it }) {
        bitmap?.let { Image(it, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize()) }
    }
}

private fun boundShader(
    item: WallpaperItem,
    w: Int,
    h: Int,
    angleDeg: Float,
    effect: OpeningEffect,
    intensity: Float,
    inner: Boolean = true
): Shader {
    val surfH = if (inner) h / (w * 0.5f) else h / w.toFloat()
    val ws = WallpaperShader.create(item)
    ws.bind(
        SurfaceSpec(w, h, 0, inner, surfH, surfH),
        (angleDeg * PI / 180.0).toFloat(), FoldWallpaperService.STILL_TIME, effect, intensity, false
    )
    return ws.shader
}

@Composable
private fun EffectTile(effect: OpeningEffect, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .aspectRatio(0.92f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
    ) {
        ShaderImage("effect:${effect.id}", Modifier.fillMaxSize()) { w, h ->
            boundShader(EFFECT_SAMPLE, w, h, EFFECT_SAMPLE_ANGLE, effect, 1.2f)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0xD9000000))))
        Text(
            effect.title,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
        )
        if (selected) {
            Box(Modifier.fillMaxSize().border(2.5.dp, MaterialTheme.colorScheme.primary, shape))
            CheckBadge(Modifier.align(Alignment.TopEnd).padding(8.dp))
        }
    }
}

@Composable
private fun QuickToggles(
    foldEffect: Boolean,
    onFoldEffect: (Boolean) -> Unit,
    motion: Boolean,
    onMotion: (Boolean) -> Unit,
    pause: MotionPolicy.Pause,
    fullSwipe: Boolean,
    onFullSwipe: (Boolean) -> Unit,
    privacyChecked: Boolean,
    privacyStatus: PrivacyStatusMessage,
    privacyPermissionDenied: Boolean,
    privacyNoNotifNotice: Boolean,
    onPrivacyToggle: (Boolean) -> Unit,
    onShowPrivacyGuide: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenAccessibility: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        QuickToggle(
            title = "Fold effect",
            status = if (foldEffect) "On" else "Off, wallpaper only",
            checked = foldEffect,
            onChange = onFoldEffect,
            modifier = Modifier.weight(1f)
        )
        QuickToggle(
            title = "Full swipe",
            status = if (fullSwipe) "Both screens" else "Moving half only",
            checked = fullSwipe,
            onChange = onFullSwipe,
            modifier = Modifier.weight(1f)
        )
    }
    val privacySubtitle = when (privacyStatus) {
        PrivacyStatusMessage.RUNNING_TILT -> "On, Tilt mode"
        PrivacyStatusMessage.RUNNING -> "On, Camera mode"
        PrivacyStatusMessage.PAUSED_USER -> "Paused"
        PrivacyStatusMessage.PAUSED_CAMERA_IN_USE -> "Paused, camera busy"
        PrivacyStatusMessage.PAUSED_THERMAL -> "Paused, warm"
        PrivacyStatusMessage.PAUSED_NO_OVERLAY -> "Paused, no overlay"
        PrivacyStatusMessage.STOPPED_TAP_TO_RESUME -> "Tap to resume"
        PrivacyStatusMessage.NEEDS_CAMERA_PERMISSION -> "Needs Camera"
        PrivacyStatusMessage.NEEDS_ACCESSIBILITY_SERVICE -> "Needs Accessibility"
        PrivacyStatusMessage.OPEN_APP_TO_START -> "Open app to start"
        PrivacyStatusMessage.OFF -> "Off, angle dim"
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        QuickToggle(
            title = "Live effect",
            status = when {
                !motion -> "Off, still images"
                pause == MotionPolicy.Pause.BATTERY_SAVER -> "Paused by Battery Saver"
                else -> "On"
            },
            checked = motion,
            onChange = onMotion,
            modifier = Modifier.weight(1f)
        )
        QuickToggle(
            title = "Privacy screen",
            status = privacySubtitle,
            checked = privacyChecked,
            onChange = onPrivacyToggle,
            modifier = Modifier.weight(1f)
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Text(
            "Touching the screen wakes it up and resets the baseline position.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onShowPrivacyGuide, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
            Text("How it works")
        }
    }
    if (privacyPermissionDenied) {
        TextButton(onClick = onOpenAppSettings, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
            Text("Camera permission denied. Open App settings to allow it.")
        }
    } else if (privacyStatus == PrivacyStatusMessage.NEEDS_ACCESSIBILITY_SERVICE) {
        TextButton(onClick = onOpenAccessibility, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
            Text("Enable Lumifold accessibility in Android Settings to use Privacy screen.")
        }
    }
    if (privacyNoNotifNotice) {
        Text(
            "Notifications are off: Privacy screen still runs, but Pause and Stop notification actions are hidden.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
private fun QuickToggle(title: String, status: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier, enabled: Boolean = true) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.alpha(if (enabled) 1f else 0.5f)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Switch(checked = checked, onCheckedChange = onChange, enabled = enabled, colors = SwitchDefaults.colors(uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun TuningCard(
    effect: OpeningEffect,
    intensity: Float,
    onIntensity: (Float) -> Unit,
    onIntensityDone: () -> Unit,
    hingeAngle: FloatState,
    hasHingeSensor: Boolean,
    measuredOpen: Float,
    measuredClose: Float,
    pauseOnSaver: Boolean,
    onPauseOnSaver: (Boolean) -> Unit,
    fullSwipe: Boolean,
    symmetricInner: Boolean,
    onSymmetricInner: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsSectionCard(title = "Folding") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Effect strength", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text("${(intensity * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        "How much blur, shading and distortion the opening effect applies. The sample shows ${effect.title} on the cover screen, partly open.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = intensity,
                        onValueChange = onIntensity,
                        onValueChangeFinished = onIntensityDone,
                        valueRange = WallpaperRepository.MIN_INTENSITY..WallpaperRepository.MAX_INTENSITY,
                        colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest)
                    )
                }
                val step = (intensity * 10).roundToInt()
                Box(Modifier.width(112.dp).aspectRatio(0.92f).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    ShaderImage("strength:${effect.id}:$step", Modifier.fillMaxSize()) { w, h ->
                        boundShader(STRENGTH_SAMPLE, w, h, STRENGTH_SAMPLE_ANGLE, effect, step / 10f, inner = false)
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 6.dp))
            SwitchRow(
                title = "Pause on Battery Saver",
                body = if (pauseOnSaver) "On. The live effect pauses while Android Battery Saver is on."
                    else "Off. The live effect keeps running with Battery Saver on.",
                checked = pauseOnSaver,
                onChange = onPauseOnSaver
            )
            SwitchRow(
                title = "Mirror effect",
                body = when {
                    fullSwipe -> "Off while Full swipe is on."
                    symmetricInner -> "On. Both halves of the inner display move symmetrically."
                    else -> "Off. Only the left half moves, matching the iPhone Duo."
                },
                checked = symmetricInner && !fullSwipe,
                onChange = onSymmetricInner,
                enabled = !fullSwipe
            )
        }

        SettingsSectionCard(title = "Privacy screen") {
            PrivacySettingsSection()
        }

        SettingsSectionCard(title = "Permissions & Android settings") {
            AppGlassRow()
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 6.dp))
            FoldSettingRow()
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                Text("DIAGNOSTICS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                HingeDiagnostic(hingeAngle, hasHingeSensor)
                DiagnosticLine("Screen switch when opening", formatMeasured(measuredOpen))
                DiagnosticLine("Screen switch when closing", formatMeasured(measuredClose))
            }
        }
    }
}

@Composable
private fun PrivacyAngleDiagram(modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHighest
    val onSurface = MaterialTheme.colorScheme.onSurface
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(110.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        val cx = size.width * 0.5f
        val phoneY = size.height * 0.78f
        val coneR = size.height * 0.68f

        // Outer dark privacy zone (wide angles)
        drawArc(
            color = onSurface.copy(alpha = 0.14f),
            startAngle = 195f,
            sweepAngle = 150f,
            useCenter = true,
            topLeft = Offset(cx - coneR, phoneY - coneR),
            size = Size(coneR * 2f, coneR * 2f)
        )
        // Middle progressive-fade zone
        drawArc(
            color = primary.copy(alpha = 0.22f),
            startAngle = 225f,
            sweepAngle = 90f,
            useCenter = true,
            topLeft = Offset(cx - coneR, phoneY - coneR),
            size = Size(coneR * 2f, coneR * 2f)
        )
        // Center clear viewing cone (0% dim)
        drawArc(
            color = primary.copy(alpha = 0.48f),
            startAngle = 248f,
            sweepAngle = 44f,
            useCenter = true,
            topLeft = Offset(cx - coneR, phoneY - coneR),
            size = Size(coneR * 2f, coneR * 2f)
        )
        // Phone body at bottom center
        val phoneW = 68.dp.toPx()
        val phoneH = 10.dp.toPx()
        drawRoundRect(
            color = onSurface,
            topLeft = Offset(cx - phoneW / 2f, phoneY - phoneH / 2f),
            size = Size(phoneW, phoneH),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
        // Viewer dot at top center
        drawCircle(
            color = primary,
            radius = 7.dp.toPx(),
            center = Offset(cx, phoneY - coneR * 0.85f)
        )
        drawCircle(
            color = surfaceHigh,
            radius = 3.dp.toPx(),
            center = Offset(cx, phoneY - coneR * 0.85f)
        )
        // Guide arc outline
        val outline = Path().apply {
            moveTo(cx, phoneY)
            lineTo(cx - coneR * 0.37f, phoneY - coneR * 0.93f)
            moveTo(cx, phoneY)
            lineTo(cx + coneR * 0.37f, phoneY - coneR * 0.93f)
        }
        drawPath(outline, color = primary.copy(alpha = 0.7f), style = Stroke(width = 1.5.dp.toPx()))
    }
}

@Composable
private fun PrivacyGuideCard(title: String, body: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PrivacyFirstUseDialog(
    onDismiss: () -> Unit,
    onSelectMode: (PrivacyMode) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("How Privacy Screen Works") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrivacyAngleDiagram()
                PrivacyGuideCard(
                    title = "1. Gradual Dimming & Tap to Restore",
                    body = "Your screen stays crystal clear straight ahead and fades progressively darker as the viewing angle widens. Tap anywhere on the screen to restore full brightness immediately."
                )
                PrivacyGuideCard(
                    title = "2. Tilt Mode (No Camera, Low Battery)",
                    body = "Uses the phone's 3D motion sensor re-anchored on every tap. Zero camera use, no green dot, and negligible battery drain. Does not detect onlookers if the phone stays still."
                )
                PrivacyGuideCard(
                    title = "3. Camera Mode (Face Angle & Onlookers)",
                    body = "Uses the front camera on device only (no images stored or sent). Adaptive FPS drops to ~2 fps while you hold still to save battery, but keeps Android's green camera indicator visible and uses extra battery."
                )
                Text(
                    "Limit: Software cannot narrow hardware pixel angles. For true optical side-angle blocking while you look at the screen, use a physical louver privacy film.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
                Button(onClick = { onSelectMode(PrivacyMode.TILT) }) {
                    Text("Use Tilt mode (no camera)")
                }
                OutlinedButton(onClick = { onSelectMode(PrivacyMode.CAMERA) }) {
                    Text("Use Camera mode")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } }
    )
}

@Composable
private fun PrivacySettingsSection() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val privacySnapshot by PrivacyState.snapshot.collectAsState()
    var mode by remember { mutableStateOf(WallpaperRepository.getPrivacyMode(context)) }
    var scope by remember { mutableStateOf(WallpaperRepository.getPrivacyScope(context)) }
    var sensitivityLevel by remember { mutableFloatStateOf(WallpaperRepository.getPrivacySensitivityLevel(context)) }
    var delayMs by remember { mutableFloatStateOf(WallpaperRepository.getPrivacyHideDelayMs(context).toFloat()) }
    var hideOnOnlooker by remember { mutableStateOf(WallpaperRepository.isPrivacyHideOnOnlooker(context)) }
    var calibrating by remember { mutableStateOf(false) }
    var calMessage by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Detection mode: Tilt uses zero camera and minimal battery; Camera tracks your actual face angle and onlookers with Adaptive FPS.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = mode == PrivacyMode.TILT,
                onClick = {
                    mode = PrivacyMode.TILT
                    val wasOn = PrivacyController.isActive(context)
                    WallpaperRepository.setPrivacyMode(context, PrivacyMode.TILT)
                    if (wasOn) PrivacyController.start(context, PrivacyMode.TILT)
                },
                label = { Text("Tilt (no camera)") }
            )
            FilterChip(
                selected = mode == PrivacyMode.CAMERA,
                onClick = {
                    mode = PrivacyMode.CAMERA
                    val wasOn = PrivacyController.isActive(context)
                    WallpaperRepository.setPrivacyMode(context, PrivacyMode.CAMERA)
                    if (wasOn) {
                        val res = PrivacyController.start(context, PrivacyMode.CAMERA)
                        if (res is PrivacyStartResult.Refused) {
                            Toast.makeText(context, "Toggle Privacy screen on the home page to grant Camera permission.", Toast.LENGTH_LONG).show()
                        }
                    }
                },
                label = { Text("Camera (face)") }
            )
        }
        Text(
            "Panels: Both gates whichever panel is lit, since this phone lights one display at a time.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("INNER" to "Inner only", "COVER" to "Cover only", "BOTH" to "Both").forEach { (key, label) ->
                FilterChip(
                    selected = scope == key,
                    onClick = {
                        scope = key
                        WallpaperRepository.setPrivacyScope(context, key)
                    },
                    label = { Text(label) }
                )
            }
        }
        val (clearDegF, fullDegF) = WallpaperRepository.privacyAnglesForLevel(sensitivityLevel)
        val clearDeg = clearDegF.roundToInt()
        val fullDeg = fullDegF.roundToInt()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Angle sensitivity", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text("${(sensitivityLevel * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Text(
            "Higher sensitivity dims sooner as you tilt (starts at ${clearDeg}\u00B0, fully private by ${fullDeg}\u00B0).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = sensitivityLevel,
            onValueChange = {
                sensitivityLevel = it
                WallpaperRepository.setPrivacySensitivityLevel(context, it)
            },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest)
        )
        if (mode == PrivacyMode.CAMERA) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Look-away delay", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text("${"%.1f".format(delayMs / 1000f)} s", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Slider(
                value = delayMs,
                onValueChange = { delayMs = it },
                onValueChangeFinished = { WallpaperRepository.setPrivacyHideDelayMs(context, delayMs.toLong()) },
                valueRange = 200f..1000f,
                steps = 7,
                colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest)
            )
            SwitchRow(
                title = "Hide when someone else looks",
                body = if (hideOnOnlooker) "On. Blacks out when a second face turns toward the screen."
                    else "Off. Only dims when you look away or leave.",
                checked = hideOnOnlooker,
                onChange = {
                    hideOnOnlooker = it
                    WallpaperRepository.setPrivacyHideOnOnlooker(context, it)
                }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    enabled = !calibrating && privacySnapshot.running,
                    onClick = {
                        calibrating = true
                        calMessage = "Look at the center of the screen for 2 seconds..."
                        coroutineScope.launch {
                            val panel = PrivacyState.snapshot.value.faceSummary.panel
                            val cal = PrivacyCalibration(panel)
                            val endAt = android.os.SystemClock.uptimeMillis() + PrivacyCalibration.DURATION_MS
                            while (android.os.SystemClock.uptimeMillis() < endAt) {
                                cal.addSample(PrivacyState.snapshot.value.faceSummary)
                                delay(120L)
                            }
                            calMessage = when (val res = cal.finish()) {
                                is CalibrationResult.Success -> {
                                    WallpaperRepository.setPrivacyCalibration(
                                        context,
                                        inner = res.panel == PrivacyPanel.INNER,
                                        yawDeg = res.yawDeg,
                                        pitchDeg = res.pitchDeg
                                    )
                                    "Saved ${res.panel.name.lowercase()} calibration (yaw ${"%.1f".format(res.yawDeg)}, pitch ${"%.1f".format(res.pitchDeg)})."
                                }
                                is CalibrationResult.Rejected -> res.message
                            }
                            calibrating = false
                        }
                    }
                ) { Text(if (calibrating) "Calibrating..." else "Calibrate") }
                TextButton(onClick = {
                    WallpaperRepository.resetPrivacyCalibration(context)
                    calMessage = "Calibration reset to 0 degrees for both panels."
                }) { Text("Reset") }
            }
            if (!privacySnapshot.running) {
                Text(
                    "Turn Privacy screen on in Camera mode to calibrate.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            calMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Quick Settings tile", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Toggle Privacy screen from Android's swipe-down Quick Settings shade.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = {
                    val sbm = context.getSystemService(StatusBarManager::class.java)
                    sbm?.requestAddTileService(
                        ComponentName(context, PrivacyScreenTileService::class.java),
                        "Privacy screen",
                        android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_tile_privacy),
                        context.mainExecutor
                    ) { result ->
                        val msg = when (result) {
                            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Added Privacy screen to Quick Settings."
                            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "Privacy screen tile is already in Quick Settings."
                            else -> null
                        }
                        if (msg != null) Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            ) { Text("Add tile") }
        }
    }
}

@Composable
private fun FoldSettingRow() {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text("Android fold settings", style = MaterialTheme.typography.titleSmall)
        Text(
            "Set Continue using apps on fold to Always. That turns the cover on as you close, instead of waiting behind the lock screen. Android swaps panels at about 90 degrees when opening and below 45 when closing; apps cannot change these angles.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(
            onClick = {
                runCatching { context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            },
            contentPadding = PaddingValues(horizontal = 0.dp)
        ) { Text("Open Display settings") }
    }
}

@Composable
private fun AppGlassRow() {
    val context = LocalContext.current
    val access = rememberOverAppsAccess()
    val allowed = access.overlay
    val accessible = access.accessibility
    Column(Modifier.fillMaxWidth()) {
        SwitchRow(
            title = "Allow display over other apps",
            body = if (allowed) {
                "Allowed. Draws the fold effect over an open app. Tap, then select Lumifold in the Android list to manage it."
            } else {
                "Not allowed. Tap, then select Lumifold in the Android list to allow the fold effect over an open app."
            },
            checked = allowed,
            onChange = { openOverlaySettings(context) }
        )
        SwitchRow(
            title = "Lumifold accessibility",
            body = if (accessible) "Enabled. Tap, then select Lumifold in Android Accessibility to manage this service."
                else "Disabled. Tap, then select Lumifold in Android Accessibility to enable effects over apps.",
            checked = accessible,
            onChange = { openAccessibilitySettings(context) }
        )
    }
}

/** Whether the two permissions the effect over apps needs are on, re-read whenever the app resumes. */
private class OverAppsAccess(overlay: Boolean, accessibility: Boolean) {
    var overlay by mutableStateOf(overlay)
    var accessibility by mutableStateOf(accessibility)
}

@Composable
private fun rememberOverAppsAccess(): OverAppsAccess {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val access = remember(context) { OverAppsAccess(Settings.canDrawOverlays(context), isAccessibilityOn(context)) }
    DisposableEffect(lifecycle, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                access.overlay = Settings.canDrawOverlays(context)
                access.accessibility = isAccessibilityOn(context)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return access
}

private fun isAccessibilityOn(context: Context): Boolean = context.getSystemService(AccessibilityManager::class.java)
    ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
    ?.any { it.resolveInfo.serviceInfo.name == FoldAccessibilityService::class.java.name &&
        it.resolveInfo.serviceInfo.packageName == context.packageName } == true

private fun openOverlaySettings(context: Context) {
    val appUri = "package:${context.packageName}".toUri()
    // Per-app routes are available on Pixel; retain public routes for other Android builds.
    runCatching { context.startActivity(Intent("android.settings.MANAGE_APP_OVERLAY_PERMISSION", appUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .recoverCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, appUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { Toast.makeText(context, "Open Android Settings to manage this permission.", Toast.LENGTH_LONG).show() }
}

private fun openAccessibilitySettings(context: Context) {
    runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        .onFailure { Toast.makeText(context, "Open Android Settings, then Accessibility and Lumifold.", Toast.LENGTH_LONG).show() }
}

/**
 * First-run prompt for the effect over apps. It stays until both permissions are on or the user
 * answers "Not now"; Advanced settings keep the same switches afterwards.
 */
@Composable
private fun OverAppsSetupDialog(access: OverAppsAccess, onNotNow: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Set up the effect over apps") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "On Home the wallpaper draws the fold effect. To show it while an app is open, and to keep the cover on until about 90 degrees there too, turn on these two Android settings. Lumifold takes no screenshots and does not read what is on screen.",
                    style = MaterialTheme.typography.bodyMedium
                )
                SetupStep("1. Display over other apps", access.overlay) { openOverlaySettings(context) }
                SetupStep("2. Lumifold accessibility", access.accessibility) { openAccessibilitySettings(context) }
                Text(
                    "If Android says the accessibility setting is restricted: open Android Settings, Apps, Lumifold, tap the three-dot menu, choose Allow restricted settings, then try step 2 again.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onNotNow) { Text("Not now") } }
    )
}

@Composable
private fun SetupStep(title: String, done: Boolean, onTurnOn: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        if (done) Text("On", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        else OutlinedButton(onClick = onTurnOn) { Text("Turn on") }
    }
}

@Composable
private fun HingeDiagnostic(hingeAngle: FloatState, hasHingeSensor: Boolean) {
    val angle = hingeAngle.floatValue
    DiagnosticLine(
        "Hinge sensor",
        when {
            !hasHingeSensor -> "Not available on this device"
            angle.isNaN() -> "Waiting for data"
            else -> "${angle.roundToInt()}\u00B0"
        }
    )
}

private fun formatMeasured(angle: Float) =
    if (angle.isNaN()) "Not measured yet" else "${angle.roundToInt()}\u00B0"

@Composable
private fun DiagnosticLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SwitchRow(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(vertical = 6.dp)
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest)
        )
    }
}

@Composable
private fun KindChips(liveOnly: Boolean?, onSelect: (Boolean?) -> Unit) {
    val options = listOf(null to "All", true to "Live", false to "Still")
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
    ) {
        Row(Modifier.padding(4.dp)) {
            options.forEach { (value, label) ->
                val selected = liveOnly == value
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) MaterialTheme.colorScheme.inverseSurface else Color.Transparent)
                        .clickable { onSelect(value) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) MaterialTheme.colorScheme.inverseOnSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryChips(selected: WallpaperCategory?, onSelect: (WallpaperCategory?) -> Unit) {
    val options = listOf<WallpaperCategory?>(null) + WallpaperCategory.entries
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { c ->
            FilterChip(
                selected = c == selected,
                onClick = { onSelect(c) },
                label = { Text(c?.label ?: "All") },
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    }
}

@Composable
private fun WallpaperTile(item: WallpaperItem, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier
            .aspectRatio(0.9f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
    ) {
        WallpaperThumbnail(item, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0xCC000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            Text(item.title, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.category.label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
        }
        Text(
            if (item.isLive) "Live" else "Still",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .background(Color(0x99000000), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        )
        if (selected) {
            Box(Modifier.fillMaxSize().border(2.5.dp, MaterialTheme.colorScheme.primary, shape))
            CheckBadge(Modifier.align(Alignment.TopEnd).padding(10.dp))
        }
    }
}

@Composable
private fun CheckBadge(modifier: Modifier) {
    Box(
        modifier.size(24.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(CheckIcon, contentDescription = "Selected", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
    }
}

@Composable
internal fun WallpaperThumbnail(item: WallpaperItem, modifier: Modifier) {
    AndroidView(
        factory = {
            FoldPreviewView(it).apply {
                flat = true
                handleTouches = false
            }
        },
        update = { view ->
            view.flat = true
            view.handleTouches = false
            view.setAutoPlay(false)
            view.setWallpaper(item)
            view.setEffect(OpeningEffect.WINDOW, 1f, item.isLive, foldEffect = false)
            view.refreshVideo()
        },
        modifier = modifier
    )
}

private const val WATCH_FACE_RELEASE = "https://github.com/bendourthe/Lumifold/releases/latest"

private val WATCH_FACE_STEPS = listOf(
    "Download lumifold-watchface.apk from the latest release.",
    "On the watch, turn on Developer options, then Wireless debugging.",
    "Install it from a computer with adb install lumifold-watchface.apk, then long-press the watch face and pick Lumifold Flow."
)

@Composable
private fun WatchFaceCard(onOpenRelease: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(
                painter = painterResource(R.drawable.watch_face_preview),
                contentDescription = "Lumifold Flow watch face",
                modifier = Modifier.size(220.dp).align(Alignment.CenterHorizontally)
            )
            Text(
                "Animated light patterns, weather, air quality, rain, Fitbit stats, heart rate zones and Flashlight and Home buttons.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            WATCH_FACE_STEPS.forEachIndexed { index, step ->
                Row {
                    Text("${index + 1}.", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, modifier = Modifier.width(20.dp))
                    Text(step, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Button(
                onClick = onOpenRelease,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp)
            ) { Text("Open the GitHub release") }
        }
    }
}

@Composable
private fun ApplyBar(active: Boolean, onOpenPicker: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)) {
        if (active) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.size(8.dp).background(Color(0xFF4ADE80), CircleShape))
                Text(
                    "Live wallpaper active. Changes apply instantly.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(start = 10.dp)
                )
                TextButton(onClick = onOpenPicker) { Text("Reapply") }
            }
        } else {
            Button(
                onClick = onOpenPicker,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Set as wallpaper", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

internal val PlayIcon: ImageVector = ImageVector.Builder("Play", 24.dp, 24.dp, 24f, 24f).apply {
    path(fill = SolidColor(Color.White)) {
        moveTo(8f, 5.5f); lineTo(19f, 12f); lineTo(8f, 18.5f); close()
    }
}.build()

internal val PauseIcon: ImageVector = ImageVector.Builder("Pause", 24.dp, 24.dp, 24f, 24f).apply {
    path(fill = SolidColor(Color.White)) {
        moveTo(7f, 5.5f); lineTo(10.5f, 5.5f); lineTo(10.5f, 18.5f); lineTo(7f, 18.5f); close()
        moveTo(13.5f, 5.5f); lineTo(17f, 5.5f); lineTo(17f, 18.5f); lineTo(13.5f, 18.5f); close()
    }
}.build()

internal val CheckIcon: ImageVector = ImageVector.Builder("Check", 24.dp, 24.dp, 24f, 24f).apply {
    path(stroke = SolidColor(Color.White), strokeLineWidth = 2.6f) {
        moveTo(5.5f, 12.5f); lineTo(10f, 17f); lineTo(18.5f, 7.5f)
    }
}.build()

internal val BackIcon: ImageVector = ImageVector.Builder("Back", 24.dp, 24.dp, 24f, 24f).apply {
    path(stroke = SolidColor(Color.White), strokeLineWidth = 2.2f) {
        moveTo(19f, 12f); lineTo(5.5f, 12f)
        moveTo(11f, 6f); lineTo(5f, 12f); lineTo(11f, 18f)
    }
}.build()
