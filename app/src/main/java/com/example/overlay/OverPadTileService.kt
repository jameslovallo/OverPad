package com.example.overlay

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.OverPadApplication
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Notification-pane Quick Settings tile to toggle the OverPad virtual controller
 * directly without leaving an active game or cloud-streaming session.
 */
class OverPadTileService : TileService() {

    private var listeningScope: CoroutineScope? = null
    private var stateCollectorJob: Job? = null

    override fun onTileAdded() {
        super.onTileAdded()
        (application as? OverPadApplication)?.markQsTileAdded(true)
        syncTile()
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
        (application as? OverPadApplication)?.markQsTileAdded(false)
    }

    override fun onStartListening() {
        super.onStartListening()
        val app = application as? OverPadApplication
        app?.markQsTileAdded(true)
        syncTile()

        stateCollectorJob?.cancel()
        listeningScope?.cancel()
        if (app != null) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            listeningScope = scope
            stateCollectorJob = scope.launch {
                app.overlayState.collect {
                    syncTile()
                }
            }
        }
    }

    override fun onStopListening() {
        stateCollectorJob?.cancel()
        stateCollectorJob = null
        listeningScope?.cancel()
        listeningScope = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val app = application as? OverPadApplication
        val isRunning = isOverlayActuallyRunning(app)

        if (isRunning) {
            app?.markOverlayStoppedByUser()
            app?.shizukuBridge?.setOverlayActive(false)
            OverPadOverlayService.stop(this)
            updateTileState(active = false, subtitleText = "Off")
            return
        }

        if (app?.refreshPhysicalControllerState()?.isConnected == true) {
            syncTile()
            return
        }

        if (!Settings.canDrawOverlays(this)) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            launchAndCollapse(permIntent, requestCode = 10)
            return
        }

        app?.markOverlayStartedManually()
        val startedDirectly = runCatching {
            app?.shizukuBridge?.refreshStatusAndAutoConnect()
            OverPadOverlayService.start(this)
        }.isSuccess

        if (!startedDirectly) {
            // Fallback for Android 14+ OEMs that restrict FGS start directly from TileService
            val toggleIntent = Intent(this, QuickOverlayToggleActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            launchAndCollapse(toggleIntent, requestCode = 11)
        } else {
            syncTile()
        }
    }

    private fun isOverlayActuallyRunning(app: OverPadApplication?): Boolean {
        val runtime = app?.overlayState?.value
        val stateRunning = runtime?.isRunning == true
        val serviceOrSplitActive = OverPadOverlayService.isServiceRunning || app?.isAppInMultiWindow?.value == true
        if (stateRunning && !serviceOrSplitActive) {
            app?.updateOverlayState {
                it.copy(isRunning = false, isOverlaySettingsOpen = false, isOverlayEditMode = false)
            }
            return false
        }
        return stateRunning && serviceOrSplitActive
    }

    private fun syncTile() {
        val tile = qsTile ?: return
        val app = application as? OverPadApplication
        val isRunning = isOverlayActuallyRunning(app)
        val runtime = app?.overlayState?.value
        val canDraw = Settings.canDrawOverlays(this)
        val physicalControllerConnected = app?.refreshPhysicalControllerState()?.isConnected == true

        tile.label = getString(R.string.qs_tile_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_gamepad)
        tile.state = when {
            isRunning -> Tile.STATE_ACTIVE
            physicalControllerConnected -> Tile.STATE_UNAVAILABLE
            !canDraw -> Tile.STATE_INACTIVE
            else -> Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                isRunning -> runtime?.activePreset?.name ?: "Active"
                physicalControllerConnected -> "Controller connected"
                !canDraw -> "Setup needed"
                else -> "Off"
            }
        }
        tile.contentDescription = when {
            isRunning -> "Disable OverPad virtual controller"
            physicalControllerConnected -> "Physical controller connected; OverPad overlay disabled"
            else -> "Enable OverPad virtual controller"
        }
        tile.updateTile()
    }

    private fun updateTileState(active: Boolean, subtitleText: String) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.qs_tile_label)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_gamepad)
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = subtitleText
        }
        tile.updateTile()
    }

    private fun launchAndCollapse(intent: Intent, requestCode: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                requestCode,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
