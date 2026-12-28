package com.example.overlay

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.app.ServiceCompat
import androidx.core.view.ViewCompat
import com.example.OverPadApplication
import com.example.model.ControlEdgeFlush
import com.example.model.ControlPlacement
import com.example.model.ControlType
import com.example.model.ControllerPreset
import com.example.ui.gamepad.FpsRightLookZoneSurface
import com.example.ui.gamepad.GamepadControlNode
import com.example.ui.gamepad.LeftMoveZoneSurface
import com.example.ui.theme.OverPadTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

class OverPadOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var windowManager: WindowManager
    private lateinit var app: OverPadApplication
    private val lifecycleOwner = OverlayLifecycleOwner()

    private val activeControlViews = mutableListOf<ComposeView>()
    private var orientationAnchorView: View? = null
    private var leftMoveZoneView: ComposeView? = null
    private var fpsZoneView: ComposeView? = null
    private var hudOverlayView: ComposeView? = null
    private var editOverlayView: ComposeView? = null

    private var orientationWaitJob: Job? = null
    private var orientationWaitTimedOut = false
    private var lastForceLandscape: Boolean? = null
    private var forceLandscapeOverlay: Boolean = true
    private var lastRenderedSignature: String? = null
    private var lastHudWindowSize: Pair<Int, Int>? = null
    private var lastEditWindowSize: Pair<Int, Int>? = null
    private var cachedPresets: List<ControllerPreset> = emptyList()
    private var pendingPresetSave: ControllerPreset? = null
    private var presetSaveJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        app = application as OverPadApplication
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        lifecycleOwner.onCreate()

        val initialState = app.overlayState.value
        startForegroundCompat(initialState.activePreset.name, initialState.isRunning)
        isMonitoringServiceStarted = true
        isServiceRunning = initialState.isRunning
        app.shizukuBridge.setOverlayActive(initialState.isRunning)
        OverlayNotificationHelper.requestTileUpdate(this)

        serviceScope.launch {
            app.repository.presetsFlow.collect { list ->
                cachedPresets = list
                if (list.isNotEmpty()) {
                    val state = app.overlayState.value
                    val hasPendingSave = pendingPresetSave != null || presetSaveJob?.isActive == true
                    if (!hasPendingSave && !state.isOverlayEditMode && !state.isOverlaySettingsOpen) {
                        val currentId = state.activePreset.id
                        val updated = list.firstOrNull { it.id == currentId }
                        if (updated != null && updated != state.activePreset) {
                            app.updateOverlayState { it.copy(activePreset = updated) }
                        }
                    }
                }
            }
        }

        serviceScope.launch {
            var lastPresetName: String? = null
            combine(
                app.overlayState,
                app.isAppInMultiWindow,
                app.isMainActivityVisible
            ) { state, inMultiWindow, mainActivityVisible ->
                Triple(state, inMultiWindow, mainActivityVisible)
            }.collect { (state, inMultiWindow, mainActivityVisible) ->
                if (state.isRunning) {
                    syncOverlayWindows(
                        preset = state.activePreset,
                        isSettingsOpen = state.isOverlaySettingsOpen,
                        isEditMode = state.isOverlayEditMode,
                        isInMultiWindow = inMultiWindow,
                        isMainActivityVisible = mainActivityVisible
                    )
                } else {
                    clearAllOverlayViews()
                }
                if (state.isRunning && state.activePreset.name != lastPresetName) {
                    lastPresetName = state.activePreset.name
                    OverlayNotificationHelper.updateActiveNotificationIfPossible(
                        this@OverPadOverlayService,
                        state.activePreset.name
                    )
                    OverlayNotificationHelper.requestTileUpdate(this@OverPadOverlayService)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                app.markOverlayStoppedByUser()
                hideOverlay()
                return START_NOT_STICKY
            }
            ACTION_HIDE -> {
                hideOverlay()
                return START_NOT_STICKY
            }
            ACTION_MONITOR -> {
                if (!app.overlayState.value.isRunning) {
                    startForegroundCompat(app.overlayState.value.activePreset.name, isOverlayActive = false)
                }
                return START_NOT_STICKY
            }
            ACTION_START -> {
                if (!Settings.canDrawOverlays(this) && !app.isAppInMultiWindow.value) {
                    app.updateOverlayState { it.copy(isRunning = false, isOverlaySettingsOpen = false, isOverlayEditMode = false) }
                    hideOverlay()
                    return START_NOT_STICKY
                }
                if (!app.overlayState.value.isRunning && app.refreshPhysicalControllerState().isConnected) {
                    app.updateOverlayState { it.copy(isRunning = false, isOverlaySettingsOpen = false, isOverlayEditMode = false) }
                    hideOverlay()
                    return START_NOT_STICKY
                }
                isServiceRunning = true
                app.updateOverlayState { it.copy(isRunning = true, isOverlaySettingsOpen = false, isOverlayEditMode = false) }
                app.shizukuBridge.refreshStatusAndAutoConnect()
                // onCreate() ran with isRunning=false when the service started as a background
                // monitor, so mark the bridge active here to create/resume the spoofed gamepad.
                app.shizukuBridge.setOverlayActive(true)
                startForegroundCompat(app.overlayState.value.activePreset.name, isOverlayActive = true)
                orientationWaitTimedOut = false
                orientationWaitJob?.cancel()
                lastRenderedSignature = null
                val state = app.overlayState.value
                syncOverlayWindows(
                    preset = state.activePreset,
                    isSettingsOpen = state.isOverlaySettingsOpen,
                    isEditMode = state.isOverlayEditMode,
                    isInMultiWindow = app.isAppInMultiWindow.value
                )
                OverlayNotificationHelper.requestTileUpdate(this)
            }
            ACTION_REFRESH -> {
                if (!app.overlayState.value.isRunning) {
                    clearAllOverlayViews()
                    return START_NOT_STICKY
                }
                if (!Settings.canDrawOverlays(this) && !app.isAppInMultiWindow.value) {
                    isServiceRunning = false
                    app.updateOverlayState { it.copy(isRunning = false, isOverlaySettingsOpen = false, isOverlayEditMode = false) }
                    OverlayNotificationHelper.requestTileUpdate(this)
                    stopSelf()
                    return START_NOT_STICKY
                }
                val state = app.overlayState.value
                syncOverlayWindows(
                    preset = state.activePreset,
                    isSettingsOpen = state.isOverlaySettingsOpen,
                    isEditMode = state.isOverlayEditMode,
                    isInMultiWindow = app.isAppInMultiWindow.value
                )
            }
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        orientationWaitJob?.cancel()
        orientationWaitJob = null
        orientationWaitTimedOut = false
        val state = app.overlayState.value
        if (state.isRunning) {
            syncOverlayWindows(
                preset = state.activePreset,
                isSettingsOpen = state.isOverlaySettingsOpen,
                isEditMode = state.isOverlayEditMode,
                isInMultiWindow = app.isAppInMultiWindow.value
            )
        } else {
            clearAllOverlayViews()
        }
    }

    private fun hideOverlay() {
        isServiceRunning = false
        orientationWaitJob?.cancel()
        app.shizukuBridge.setOverlayActive(false)
        app.updateOverlayState {
            it.copy(isRunning = false, isOverlaySettingsOpen = false, isOverlayEditMode = false)
        }
        clearAllOverlayViews()
        if (app.hasBoundAppBindings()) {
            startForegroundCompat(app.overlayState.value.activePreset.name, isOverlayActive = false)
        } else {
            stopSelf()
        }
        OverlayNotificationHelper.requestTileUpdate(this)
    }

    override fun onDestroy() {
        isServiceRunning = false
        isMonitoringServiceStarted = false
        orientationWaitJob?.cancel()
        clearAllOverlayViews(removeOrientationAnchor = true)
        app.xInputEngine.resetAll()
        app.shizukuBridge.setOverlayActive(false)
        app.updateOverlayState {
            it.copy(
                isRunning = false,
                isOverlaySettingsOpen = false,
                isOverlayEditMode = false
            )
        }
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        app.syncQuickActionNotification()
        OverlayNotificationHelper.requestTileUpdate(this)
        lifecycleOwner.onDestroy()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun syncOverlayWindows(
        preset: ControllerPreset,
        isSettingsOpen: Boolean,
        isEditMode: Boolean,
        isInMultiWindow: Boolean = app.isAppInMultiWindow.value,
        isMainActivityVisible: Boolean = app.isMainActivityVisible.value
    ) {
        if (isInMultiWindow) {
            orientationWaitJob?.cancel()
            orientationWaitJob = null
            orientationWaitTimedOut = false
            lastForceLandscape = null
            lastRenderedSignature = null
            clearAllOverlayViews(removeOrientationAnchor = true)
            return
        }

        if (!Settings.canDrawOverlays(this)) return

        forceLandscapeOverlay = !isMainActivityVisible
        if (lastForceLandscape != forceLandscapeOverlay) {
            val hadOrientationState = lastForceLandscape != null
            lastForceLandscape = forceLandscapeOverlay
            orientationWaitJob?.cancel()
            orientationWaitJob = null
            orientationWaitTimedOut = false
            lastRenderedSignature = null
            if (hadOrientationState) {
                clearAllOverlayViews(removeOrientationAnchor = true)
            }
        }

        if (forceLandscapeOverlay) {
            ensureLandscapeOrientationAnchor()
        } else {
            removeOrientationAnchor()
        }

        val (screenW, screenH) = getScreenDimensionsPx()
        if (forceLandscapeOverlay && screenW < screenH && !orientationWaitTimedOut) {
            clearAllOverlayViews(removeOrientationAnchor = false)
            lastRenderedSignature = null
            if (orientationWaitJob?.isActive != true) {
                orientationWaitJob = serviceScope.launch {
                    delay(350L)
                    orientationWaitTimedOut = true
                    lastRenderedSignature = null
                    val current = app.overlayState.value
                    syncOverlayWindows(
                        preset = current.activePreset,
                        isSettingsOpen = current.isOverlaySettingsOpen,
                        isEditMode = current.isOverlayEditMode,
                        isInMultiWindow = app.isAppInMultiWindow.value
                    )
                }
            }
            return
        }

        if (isEditMode) {
            val targetSize = screenW to screenH
            if (editOverlayView != null && lastEditWindowSize == targetSize) {
                return
            }
            lastRenderedSignature = null
            clearAllOverlayViews(removeOrientationAnchor = false)
            attachEditOverlay(screenW, screenH)
            return
        }

        if (isSettingsOpen) {
            val targetSize = screenW to screenH
            if (hudOverlayView != null && lastHudWindowSize == targetSize) {
                return
            }
            lastRenderedSignature = null
            clearAllOverlayViews(removeOrientationAnchor = false)
            attachSettingsHudWindow(screenW, screenH)
            return
        }

        val signature = buildString {
            append(preset.id).append('|')
            append(preset.opacity).append('|')
            append(preset.leftTouchSplit).append('|')
            append(preset.leftMoveZoneEnabled).append('|')
            append(preset.fpsRightZoneEnabled).append('|')
            append(preset.triggerDragAimEnabled).append('|')
            append(screenW).append('x').append(screenH).append('|')
            preset.controls.forEach {
                append(it.type.name).append(':').append(it.anchorRight).append(',')
                    .append(it.anchorCenterX).append(',')
                    .append(it.xSteps).append(',').append(it.bottomSteps)
                    .append(',').append(it.scale).append(',').append(it.visible)
                    .append(',').append(it.resolvedShape().name).append(',').append(it.toggleable)
                    .append(',')                    .append(it.adsButton?.name ?: "")
                    .append(',').append(it.doubleTapButton?.name ?: "")
                    .append(',').append(it.doubleTapMode.name)
                    .append(',').append(it.icon?.name ?: "")
                    .append(',')                    .append(it.icon2?.name ?: "")
                    .append(',').append(it.icon3?.name ?: "")
                    .append(',').append(it.icon4?.name ?: "")
                    .append(',').append(it.dpadUpIcon?.name ?: "")
                    .append(',').append(it.dpadUpIcon2?.name ?: "")
                    .append(',').append(it.dpadDownIcon?.name ?: "")
                    .append(',').append(it.dpadDownIcon2?.name ?: "")
                    .append(',').append(it.dpadLeftIcon?.name ?: "")
                    .append(',').append(it.dpadLeftIcon2?.name ?: "")
                    .append(',').append(it.dpadRightIcon?.name ?: "")
                    .append(',').append(it.dpadRightIcon2?.name ?: "")
                    .append(';')
            }
        }

        if (signature == lastRenderedSignature) return
        lastRenderedSignature = signature

        clearAllOverlayViews(removeOrientationAnchor = false)

        // 1. Optional Left-Side Tap-Anywhere Move Zone & Right-Side FPS Look Zone behind controls
        if (preset.leftMoveZoneEnabled) {
            attachLeftMoveZoneWindow(preset, screenW, screenH)
        }
        if (preset.fpsRightZoneEnabled) {
            attachFpsLookZoneWindow(preset, screenW, screenH)
        }

        // 2. Individual visible control windows (allows touches on empty space to pass through to underlying app)
        preset.controls.filter { preset.isControlRendered(it) }.forEach { placement ->
            attachControlWindow(placement, preset, screenW, screenH)
        }
    }

    private fun ensureLandscapeOrientationAnchor() {
        if (orientationAnchorView != null) return
        val params = createOverlayLayoutParams(
            width = 1,
            height = 1,
            x = 0,
            y = 0
        ).apply {
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            screenOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        val anchor = View(this)
        runCatching {
            windowManager.addView(anchor, params)
            orientationAnchorView = anchor
        }
    }

    private fun removeOrientationAnchor() {
        orientationAnchorView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        orientationAnchorView = null
    }

    private fun attachLeftMoveZoneWindow(preset: ControllerPreset, screenW: Int, screenH: Int) {
        val split = preset.leftTouchSplit.coerceIn(0.1f, 0.9f)
        val leftW = (screenW * split).roundToInt().coerceIn(1, screenW.coerceAtLeast(1))
        val params = createOverlayLayoutParams(
            width = leftW,
            height = screenH,
            x = 0,
            y = 0
        )
        var lastExclusionRect: Rect? = null
        var activeTouchY: Float? = null
        val view = ComposeView(this).apply {
            lifecycleOwner.attachToView(this)
            addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                lastExclusionRect = updateEdgeSystemGestureExclusion(
                    view = v,
                    isLeftEdge = true,
                    centerYPx = activeTouchY,
                    previousRect = lastExclusionRect
                )
            }
            setContent {
                val settings by app.repository.userSettingsFlow.collectAsState(initial = null)
                OverPadTheme(darkTheme = true) {
                    LeftMoveZoneSurface(
                        preset = preset,
                        engine = app.xInputEngine,
                        showGuideOverlay = false,
                        hapticsEnabled = settings?.hapticFeedbackEnabled ?: true,
                        onActiveTouchYChanged = { touchY ->
                            activeTouchY = touchY
                            lastExclusionRect = updateEdgeSystemGestureExclusion(
                                view = this@apply,
                                isLeftEdge = true,
                                centerYPx = touchY,
                                previousRect = lastExclusionRect
                            )
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        runCatching {
            windowManager.addView(view, params)
            leftMoveZoneView = view
        }
    }

    private fun attachFpsLookZoneWindow(preset: ControllerPreset, screenW: Int, screenH: Int) {
        val split = preset.leftTouchSplit.coerceIn(0.1f, 0.9f)
        val leftW = (screenW * split).roundToInt().coerceIn(0, (screenW - 1).coerceAtLeast(0))
        val rightW = (screenW - leftW).coerceAtLeast(1)
        val params = createOverlayLayoutParams(
            width = rightW,
            height = screenH,
            x = leftW,
            y = 0
        )
        var lastExclusionRect: Rect? = null
        val view = ComposeView(this).apply {
            lifecycleOwner.attachToView(this)
            addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                lastExclusionRect = updateEdgeSystemGestureExclusion(
                    view = v,
                    isLeftEdge = false,
                    centerYPx = null,
                    previousRect = lastExclusionRect
                )
            }
            setContent {
                val settings by app.repository.userSettingsFlow.collectAsState(initial = null)
                OverPadTheme(darkTheme = true) {
                    FpsRightLookZoneSurface(
                        preset = preset,
                        engine = app.xInputEngine,
                        showGuideOverlay = false,
                        antiDeadzone = settings?.fpsAntiDeadzone
                            ?: com.example.xinput.TouchMouseLookFilter.DEFAULT_ANTI_DEADZONE,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        runCatching {
            windowManager.addView(view, params)
            fpsZoneView = view
        }
    }

    private fun updateEdgeSystemGestureExclusion(
        view: View,
        isLeftEdge: Boolean,
        centerYPx: Float?,
        previousRect: Rect?
    ): Rect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return previousRect
        val width = view.width
        val height = view.height
        if (width <= 0 || height <= 0) return previousRect

        val density = view.resources.displayMetrics.density
        val edgeWidthPx = (48f * density).roundToInt().coerceIn(1, width)
        // Android caps system gesture exclusion along each vertical edge at 200dp.
        val bandHeightPx = (200f * density).roundToInt().coerceIn(1, height)
        val centerY = (centerYPx ?: (height / 2f)).roundToInt().coerceIn(0, height)
        val maxTop = (height - bandHeightPx).coerceAtLeast(0)
        val top = (centerY - bandHeightPx / 2).coerceIn(0, maxTop)
        val bottom = (top + bandHeightPx).coerceAtMost(height)
        val left = if (isLeftEdge) 0 else (width - edgeWidthPx).coerceAtLeast(0)
        val right = if (isLeftEdge) edgeWidthPx else width

        val nextRect = Rect(left, top, right, bottom)
        if (
            previousRect != null &&
            previousRect.left == nextRect.left &&
            previousRect.right == nextRect.right &&
            abs(previousRect.top - nextRect.top) <= 12 &&
            abs(previousRect.bottom - nextRect.bottom) <= 12
        ) {
            return previousRect
        }
        ViewCompat.setSystemGestureExclusionRects(view, listOf(nextRect))
        return nextRect
    }

    private fun attachControlWindow(
        placement: ControlPlacement,
        preset: ControllerPreset,
        screenW: Int,
        screenH: Int
    ) {
        val density = resources.displayMetrics.density
        val bounds = placement.resolveBoundsPx(
            canvasWidthPx = screenW.toFloat(),
            canvasHeightPx = screenH.toFloat(),
            density = density,
            scaleMultiplier = 1f
        )
        val widthPx = bounds.width.coerceAtLeast(1)
        val heightPx = bounds.height.coerceAtLeast(1)
        val neighborBounds = preset.controls
            .filter { preset.isControlRendered(it) }
            .map {
                it.resolveBoundsPx(
                    canvasWidthPx = screenW.toFloat(),
                    canvasHeightPx = screenH.toFloat(),
                    density = density
                )
            }
        val flushEdges = ControlEdgeFlush.between(
            bounds = bounds,
            canvasWidthPx = screenW.toFloat(),
            canvasHeightPx = screenH.toFloat(),
            neighbors = neighborBounds
        )

        val params = createOverlayLayoutParams(
            width = widthPx,
            height = heightPx,
            x = bounds.left,
            y = bounds.top
        )

        val view = ComposeView(this).apply {
            lifecycleOwner.attachToView(this)
            setContent {
                val settings by app.repository.userSettingsFlow.collectAsState(initial = null)
                OverPadTheme(darkTheme = true) {
                    GamepadControlNode(
                        placement = placement,
                        preset = preset,
                        engine = app.xInputEngine,
                        interactive = true,
                        hapticsEnabled = settings?.hapticFeedbackEnabled ?: true,
                        antiDeadzone = settings?.fpsAntiDeadzone
                            ?: com.example.xinput.TouchMouseLookFilter.DEFAULT_ANTI_DEADZONE,
                        renderWidthDp = (widthPx / density).dp,
                        renderHeightDp = (heightPx / density).dp,
                        flushEdges = flushEdges,
                        onSettingsClick = if (placement.type == ControlType.SETTINGS) {
                            {
                                app.xInputEngine.resetAll()
                                app.updateOverlayState { it.copy(isOverlaySettingsOpen = true) }
                            }
                        } else null
                    )
                }
            }
        }

        runCatching {
            windowManager.addView(view, params)
            activeControlViews.add(view)
        }
    }

    private fun attachSettingsHudWindow(screenW: Int, screenH: Int) {
        val params = createOverlayLayoutParams(
            width = screenW,
            height = screenH,
            x = 0,
            y = 0
        )
        val view = ComposeView(this).apply {
            lifecycleOwner.attachToView(this)
            setContent {
                val runtime by app.overlayState.collectAsState()
                val presets by app.repository.presetsFlow.collectAsState(initial = cachedPresets)
                OverlaySettingsHud(
                    runtimeState = runtime,
                    allPresets = presets,
                    onSelectPreset = { selected ->
                        app.markManualPresetOverride()
                        app.updateOverlayState { it.copy(activePreset = selected, autoMatchedByApp = false) }
                        serviceScope.launch { app.repository.setDefaultPresetId(selected.id) }
                    },
                    onBindForegroundApp = { pkg, label, presetId, activityClassName ->
                        serviceScope.launch {
                            app.repository.bindAppToPreset(pkg, label, presetId, activityClassName)
                            app.updateOverlayState { it.copy(autoMatchedByApp = true) }
                        }
                    },
                    onEnterEditMode = {
                        app.updateOverlayState {
                            it.copy(isOverlaySettingsOpen = false, isOverlayEditMode = true)
                        }
                    },
                    onStopOverlay = {
                        app.markOverlayStoppedByUser()
                        stopSelf()
                    },
                    onDismiss = {
                        app.updateOverlayState { it.copy(isOverlaySettingsOpen = false) }
                    }
                )
            }
        }
        runCatching {
            windowManager.addView(view, params)
            hudOverlayView = view
            lastHudWindowSize = screenW to screenH
        }
    }

    private fun attachEditOverlay(screenW: Int, screenH: Int) {
        val params = createOverlayLayoutParams(
            width = screenW,
            height = screenH,
            x = 0,
            y = 0
        )
        val view = ComposeView(this).apply {
            lifecycleOwner.attachToView(this)
            setContent {
                val runtime by app.overlayState.collectAsState()
                val settings by app.repository.userSettingsFlow.collectAsState(initial = null)
                OverlayGridEditorScreen(
                    preset = runtime.activePreset,
                    antiDeadzone = settings?.fpsAntiDeadzone
                        ?: com.example.xinput.TouchMouseLookFilter.DEFAULT_ANTI_DEADZONE,
                    onUpdateAntiDeadzone = { boost ->
                        serviceScope.launch { app.repository.setFpsAntiDeadzone(boost) }
                    },
                    onUpdatePreset = ::persistPresetFromOverlay,
                    onFinishEdit = {
                        app.updateOverlayState { it.copy(isOverlayEditMode = false) }
                    }
                )
            }
        }
        runCatching {
            windowManager.addView(view, params)
            editOverlayView = view
            lastEditWindowSize = screenW to screenH
        }
    }

    private fun persistPresetFromOverlay(updated: ControllerPreset) {
        app.updateOverlayState { it.copy(activePreset = updated) }
        pendingPresetSave = updated
        if (presetSaveJob?.isActive != true) {
            presetSaveJob = serviceScope.launch {
                while (isActive) {
                    val next = pendingPresetSave ?: break
                    pendingPresetSave = null
                    app.repository.savePreset(next)
                }
            }
        }
    }

    private fun clearAllOverlayViews(removeOrientationAnchor: Boolean = true) {
        activeControlViews.forEach { runCatching { windowManager.removeViewImmediate(it) } }
        activeControlViews.clear()
        leftMoveZoneView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        leftMoveZoneView = null
        fpsZoneView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        fpsZoneView = null
        hudOverlayView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        hudOverlayView = null
        lastHudWindowSize = null
        editOverlayView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        editOverlayView = null
        lastEditWindowSize = null
        if (removeOrientationAnchor) {
            removeOrientationAnchor()
        }
    }

    private fun createOverlayLayoutParams(
        width: Int,
        height: Int,
        x: Int,
        y: Int
    ): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        return WindowManager.LayoutParams(
            width,
            height,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_SPLIT_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            screenOrientation = if (forceLandscapeOverlay) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            this.x = x
            this.y = y
        }
    }

    private fun getScreenDimensionsPx(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            metrics.widthPixels to metrics.heightPixels
        }
    }

    private fun startForegroundCompat(presetName: String, isOverlayActive: Boolean) {
        val notification = if (isOverlayActive) {
            OverlayNotificationHelper.buildActiveNotification(this, presetName)
        } else {
            OverlayNotificationHelper.buildMonitoringNotification(this)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                OverlayNotificationHelper.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(OverlayNotificationHelper.NOTIFICATION_ID, notification)
        }
    }

    companion object {
        @Volatile
        var isServiceRunning: Boolean = false
            private set

        @Volatile
        var isMonitoringServiceStarted: Boolean = false
            private set

        const val ACTION_START = "com.example.overpad.START_OVERLAY"
        const val ACTION_STOP = "com.example.overpad.STOP_OVERLAY"
        const val ACTION_HIDE = "com.example.overpad.HIDE_OVERLAY"
        const val ACTION_MONITOR = "com.example.overpad.MONITOR_GAMES"
        const val ACTION_REFRESH = "com.example.overpad.REFRESH_OVERLAY"

        fun start(context: Context) {
            startForegroundService(context, ACTION_START)
        }

        fun startMonitoring(context: Context) {
            startForegroundService(context, ACTION_MONITOR)
        }

        private fun startForegroundService(context: Context, action: String) {
            val intent = Intent(context, OverPadOverlayService::class.java).apply {
                this.action = action
            }
            if (isMonitoringServiceStarted) {
                context.startService(intent)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            if (isMonitoringServiceStarted) {
                runCatching {
                    context.startService(Intent(context, OverPadOverlayService::class.java).apply {
                        action = ACTION_STOP
                    })
                }
            } else {
                shutdown(context)
            }
        }

        fun hide(context: Context) {
            runCatching {
                context.startService(Intent(context, OverPadOverlayService::class.java).apply {
                    action = ACTION_HIDE
                })
            }
        }

        fun shutdown(context: Context) {
            context.stopService(Intent(context, OverPadOverlayService::class.java))
        }

        fun refresh(context: Context) {
            val intent = Intent(context, OverPadOverlayService::class.java).apply {
                action = ACTION_REFRESH
            }
            runCatching { context.startService(intent) }
        }
    }
}
