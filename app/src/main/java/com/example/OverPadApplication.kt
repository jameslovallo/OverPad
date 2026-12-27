package com.example

import android.app.Application
import android.provider.Settings
import com.example.data.OverPadDatabase
import com.example.data.OverPadPreferences
import com.example.data.OverPadRepository
import com.example.model.AppPresetBinding
import com.example.model.ControllerPreset
import com.example.model.GridSnapper
import com.example.overlay.OverPadOverlayService
import com.example.overlay.OverlayNotificationHelper
import com.example.shizuku.PhysicalControllerMonitor
import com.example.shizuku.PhysicalControllerState
import com.example.shizuku.ShizukuBridgeManager
import com.example.usage.ForegroundAppMonitor
import com.example.xinput.StickDoubleTapBinding
import com.example.xinput.XInputControllerEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class OverlayRuntimeState(
    val isRunning: Boolean = false,
    val activePreset: ControllerPreset = GridSnapper.emptyPreset(),
    val detectedPackageName: String? = null,
    val detectedAppLabel: String? = null,
    val detectedActivityClassName: String? = null,
    val autoMatchedByApp: Boolean = false,
    val isOverlaySettingsOpen: Boolean = false,
    val isOverlayEditMode: Boolean = false
)

class OverPadApplication : Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    lateinit var database: OverPadDatabase
        private set
    lateinit var preferences: OverPadPreferences
        private set
    lateinit var repository: OverPadRepository
        private set
    lateinit var foregroundAppMonitor: ForegroundAppMonitor
        private set
    lateinit var xInputEngine: XInputControllerEngine
        private set
    lateinit var shizukuBridge: ShizukuBridgeManager
        private set
    lateinit var physicalControllerMonitor: PhysicalControllerMonitor
        private set

    private val _overlayState = MutableStateFlow(OverlayRuntimeState())
    val overlayState: StateFlow<OverlayRuntimeState> = _overlayState.asStateFlow()

    private val _isAppInMultiWindow = MutableStateFlow(false)
    val isAppInMultiWindow: StateFlow<Boolean> = _isAppInMultiWindow.asStateFlow()

    private var appPresetMonitorJob: Job? = null
    private var cachedPresets: List<ControllerPreset> = emptyList()
    private var cachedBindings: List<AppPresetBinding> = emptyList()
    private var defaultPresetId: String = ""
    private var lastForegroundPackage: String? = null
    private var autoEnabledByAppPackage: String? = null
    private var suppressedAutoEnablePackage: String? = null
    private var manualOverrideForPackage: String? = null
    private val _isMainActivityVisible = MutableStateFlow(false)
    val isMainActivityVisible: StateFlow<Boolean> = _isMainActivityVisible.asStateFlow()

    fun setAppInMultiWindow(inMultiWindow: Boolean) {
        _isAppInMultiWindow.value = inMultiWindow
    }

    override fun onCreate() {
        super.onCreate()
        database = OverPadDatabase.getInstance(this)
        preferences = OverPadPreferences(this)
        repository = OverPadRepository(database.overPadDao(), preferences)
        foregroundAppMonitor = ForegroundAppMonitor(this)
        xInputEngine = XInputControllerEngine()
        shizukuBridge = ShizukuBridgeManager(this).apply {
            initialize()
        }
        physicalControllerMonitor = PhysicalControllerMonitor(
            context = this,
            ownVirtualDeviceIdProvider = { shizukuBridge.status.value.virtualDeviceId },
            isOverlayActiveProvider = { _overlayState.value.isRunning },
            onStateChanged = { syncQuickActionNotification() }
        ).apply {
            initialize()
        }
        xInputEngine.onStateUpdated = { state ->
            if (_overlayState.value.isRunning) {
                shizukuBridge.pushXInputState(state)
            }
        }

        applicationScope.launch {
            shizukuBridge.status
                .map { it.virtualDeviceId }
                .distinctUntilChanged()
                .collect {
                    physicalControllerMonitor.refresh()
                }
        }

        applicationScope.launch {
            repository.ensureDefaultPresetsSeeded()
            val settings = repository.userSettingsFlow.first()
            defaultPresetId = settings.defaultPresetId
            xInputEngine.configureUdpRelay(
                enabled = settings.udpBridgeEnabled,
                host = settings.udpHost,
                port = settings.udpPort
            )
            val presets = repository.presetsFlow.first()
            cachedPresets = presets
            val initial = cachedPresets.firstOrNull { it.id == settings.defaultPresetId }
                ?: cachedPresets.firstOrNull()
                ?: GridSnapper.emptyPreset()
            updateOverlayState { it.copy(activePreset = initial) }
            OverlayNotificationHelper.syncStandbyNotification(
                context = this@OverPadApplication,
                isOverlayRunning = _overlayState.value.isRunning,
                presetName = initial.name,
                quickActionEnabled = settings.notificationQuickActionEnabled,
                isPhysicalControllerConnected = physicalControllerMonitor.refresh().isConnected
            )
            OverlayNotificationHelper.requestTileUpdate(this@OverPadApplication)
        }

        applicationScope.launch {
            combine(
                repository.presetsFlow,
                repository.bindingsFlow,
                repository.userSettingsFlow,
                _overlayState.map { it.isRunning }.distinctUntilChanged()
            ) { presets, bindings, settings, isRunning ->
                MonitorInputs(presets, bindings, settings.defaultPresetId, isRunning)
            }.collect { (presets, bindings, prefDefaultId, isRunning) ->
                cachedPresets = presets
                val hadBindings = cachedBindings.isNotEmpty()
                cachedBindings = bindings
                defaultPresetId = prefDefaultId
                updateMonitorLoopState(shouldRun = bindings.isNotEmpty() || isRunning)
                if (hadBindings && bindings.isEmpty() && !isRunning && OverPadOverlayService.isMonitoringServiceStarted) {
                    OverPadOverlayService.stop(this@OverPadApplication)
                }
            }
        }
    }

    private data class MonitorInputs(
        val presets: List<ControllerPreset>,
        val bindings: List<AppPresetBinding>,
        val defaultPresetId: String,
        val isRunning: Boolean
    )

    private fun updateMonitorLoopState(shouldRun: Boolean) {
        if (shouldRun) {
            if (appPresetMonitorJob?.isActive != true) {
                startAppPresetMonitor()
            }
            ensureMonitorServiceStarted()
        } else {
            appPresetMonitorJob?.cancel()
            appPresetMonitorJob = null
            autoEnabledByAppPackage = null
            manualOverrideForPackage = null
        }
    }

    fun setMainActivityVisible(visible: Boolean) {
        _isMainActivityVisible.value = visible
        updateMonitorLoopState(cachedBindings.isNotEmpty() || _overlayState.value.isRunning)
    }

    private fun ensureMonitorServiceStarted() {
        if (!_isMainActivityVisible.value || cachedBindings.isEmpty()) return
        if (!foregroundAppMonitor.hasUsageAccessPermission() || !Settings.canDrawOverlays(this)) return
        if (OverPadOverlayService.isMonitoringServiceStarted) return
        runCatching { OverPadOverlayService.startMonitoring(this) }
    }

    fun triggerAppPresetCheck() {
        val shouldRun = cachedBindings.isNotEmpty() || _overlayState.value.isRunning
        updateMonitorLoopState(shouldRun)
    }

    private fun startAppPresetMonitor() {
        appPresetMonitorJob?.cancel()
        appPresetMonitorJob = applicationScope.launch {
            while (isActive) {
                evaluateForegroundAppPreset()
                delay(750L)
            }
        }
    }

    private fun bindingForForeground(
        foregroundPackage: String,
        activityClassName: String?
    ): AppPresetBinding? {
        if (foregroundPackage == packageName) return null
        val activity = activityClassName?.takeIf { it.isNotBlank() }
        val activityBinding = if (activity != null) {
            cachedBindings.firstOrNull {
                it.packageName == foregroundPackage && it.activityClassName == activity
            }
        } else {
            null
        }
        return activityBinding ?: cachedBindings.firstOrNull {
            it.packageName == foregroundPackage && it.activityClassName.isNullOrBlank()
        }
    }

    private fun evaluateForegroundAppPreset() {
        if (!foregroundAppMonitor.hasUsageAccessPermission()) return
        val foreground = foregroundAppMonitor.detectCurrentForegroundApp(lastForegroundPackage) ?: return
        val currentPkg = foreground.packageName
        if (currentPkg.isBlank()) return

        val previousRuntime = _overlayState.value
        val currentActivity = foreground.activityClassName?.takeIf { it.isNotBlank() }
            ?: previousRuntime.detectedActivityClassName.takeIf {
                previousRuntime.detectedPackageName == currentPkg
            }

        lastForegroundPackage = currentPkg
        if (currentPkg != suppressedAutoEnablePackage) {
            suppressedAutoEnablePackage = null
        }

        val matchingBinding = bindingForForeground(currentPkg, currentActivity)
        val runtime = _overlayState.value

        if (!runtime.isRunning) {
            if (matchingBinding != null && currentPkg != suppressedAutoEnablePackage) {
                val canDraw = Settings.canDrawOverlays(this) || _isAppInMultiWindow.value
                if (!canDraw || physicalControllerMonitor.refresh().isConnected) return
                val targetPreset = cachedPresets.firstOrNull { it.id == matchingBinding.presetId } ?: return
                val label = foregroundAppMonitor.resolveAppLabel(currentPkg)
                autoEnabledByAppPackage = currentPkg
                manualOverrideForPackage = null
                updateOverlayState {
                    it.copy(
                        activePreset = targetPreset,
                        detectedPackageName = currentPkg,
                        detectedAppLabel = label,
                        detectedActivityClassName = currentActivity,
                        autoMatchedByApp = true
                    )
                }
                shizukuBridge.refreshStatusAndAutoConnect()
                runCatching { OverPadOverlayService.start(this) }
            }
            return
        }

        if (currentPkg == packageName) {
            return
        }

        val isNewForegroundApp = currentPkg != runtime.detectedPackageName
        val activityChanged = !isNewForegroundApp &&
            currentActivity != null &&
            currentActivity != runtime.detectedActivityClassName

        if (matchingBinding != null) {
            if (isNewForegroundApp || activityChanged) {
                manualOverrideForPackage = null
            }
            val shouldApplyPreset = isNewForegroundApp ||
                (activityChanged && runtime.activePreset.id != matchingBinding.presetId) ||
                (currentPkg != manualOverrideForPackage && runtime.activePreset.id != matchingBinding.presetId)
            if (shouldApplyPreset) {
                val label = foregroundAppMonitor.resolveAppLabel(currentPkg)
                val targetPreset = cachedPresets.firstOrNull { it.id == matchingBinding.presetId }
                    ?: runtime.activePreset
                updateOverlayState {
                    it.copy(
                        detectedPackageName = currentPkg,
                        detectedAppLabel = label,
                        detectedActivityClassName = currentActivity,
                        autoMatchedByApp = true,
                        activePreset = targetPreset
                    )
                }
            } else if (isNewForegroundApp || activityChanged) {
                val label = foregroundAppMonitor.resolveAppLabel(currentPkg)
                updateOverlayState {
                    it.copy(
                        detectedPackageName = currentPkg,
                        detectedAppLabel = label,
                        detectedActivityClassName = currentActivity,
                        autoMatchedByApp = true
                    )
                }
            }
        } else if (autoEnabledByAppPackage != null) {
            autoEnabledByAppPackage = null
            manualOverrideForPackage = null
            val defaultPreset = cachedPresets.firstOrNull { it.id == defaultPresetId } ?: runtime.activePreset
            val label = foregroundAppMonitor.resolveAppLabel(currentPkg)
            updateOverlayState {
                it.copy(
                    detectedPackageName = currentPkg,
                    detectedAppLabel = label,
                    detectedActivityClassName = currentActivity,
                    autoMatchedByApp = false,
                    activePreset = defaultPreset
                )
            }
            OverPadOverlayService.hide(this)
        } else if (isNewForegroundApp || activityChanged) {
            manualOverrideForPackage = null
            val label = foregroundAppMonitor.resolveAppLabel(currentPkg)
            val defaultPreset = cachedPresets.firstOrNull { it.id == defaultPresetId } ?: runtime.activePreset
            updateOverlayState {
                it.copy(
                    detectedPackageName = currentPkg,
                    detectedAppLabel = label,
                    detectedActivityClassName = currentActivity,
                    autoMatchedByApp = false,
                    activePreset = defaultPreset
                )
            }
        }
    }

    fun markOverlayStartedManually() {
        autoEnabledByAppPackage = null
        suppressedAutoEnablePackage = null
    }

    fun markOverlayStoppedByUser() {
        val currentPkg = lastForegroundPackage ?: _overlayState.value.detectedPackageName
        if (!currentPkg.isNullOrBlank() && cachedBindings.any { it.packageName == currentPkg }) {
            suppressedAutoEnablePackage = currentPkg
        }
        autoEnabledByAppPackage = null
        manualOverrideForPackage = null
    }

    fun markManualPresetOverride() {
        manualOverrideForPackage = _overlayState.value.detectedPackageName ?: lastForegroundPackage
    }

    fun markQsTileAdded(added: Boolean) {
        applicationScope.launch {
            repository.setQsTileAdded(added)
        }
    }

    fun refreshPhysicalControllerState(): PhysicalControllerState {
        return physicalControllerMonitor.refresh()
    }

    fun hasBoundAppBindings(): Boolean = cachedBindings.isNotEmpty()

    fun syncQuickActionNotification() {
        applicationScope.launch {
            val settings = repository.userSettingsFlow.first()
            val runtime = _overlayState.value
            if (runtime.isRunning) {
                OverlayNotificationHelper.updateActiveNotificationIfPossible(
                    context = this@OverPadApplication,
                    presetName = runtime.activePreset.name
                )
            } else if (!OverPadOverlayService.isMonitoringServiceStarted || cachedBindings.isEmpty()) {
                OverlayNotificationHelper.syncStandbyNotification(
                    context = this@OverPadApplication,
                    isOverlayRunning = false,
                    presetName = runtime.activePreset.name,
                    quickActionEnabled = settings.notificationQuickActionEnabled,
                    isPhysicalControllerConnected = physicalControllerMonitor.refresh().isConnected
                )
            }
            OverlayNotificationHelper.requestTileUpdate(this@OverPadApplication)
        }
    }

    fun updateOverlayState(transform: (OverlayRuntimeState) -> OverlayRuntimeState) {
        val next = transform(_overlayState.value)
        _overlayState.value = next
        if (::xInputEngine.isInitialized) {
            xInputEngine.configureSprintButton(next.activePreset.sprintButton)
            xInputEngine.configureTriggerDragAim(next.activePreset.triggerDragAimEnabled)
            xInputEngine.configureAdsBindings(
                next.activePreset.controls.associate { it.type to it.adsButton }
            )
            xInputEngine.configureStickDoubleTapBindings(
                next.activePreset.controls
                    .filter { com.example.model.isStickDoubleTapSource(it.type) }
                    .associate { placement ->
                        placement.type to placement.doubleTapButton?.let { button ->
                            StickDoubleTapBinding(button = button, mode = placement.doubleTapMode)
                        }
                    }
            )
        }
    }
}
