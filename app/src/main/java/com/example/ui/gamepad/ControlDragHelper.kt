package com.example.ui.gamepad

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import com.example.model.ControlPlacement
import com.example.model.ControlType
import com.example.model.GridSnapper
import com.example.model.resolveBoundsPx
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Pure hit-testing, device aspect ratio, and fixed-canvas drag math shared by the in-app
 * Layout Editor and the floating Overlay Grid Editor.
 */
object ControlDragHelper {

    fun deviceLandscapeAspectRatio(context: Context): Float {
        val windowManager = context.getSystemService(WindowManager::class.java)
        val (w, h) = if (windowManager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            bounds.width().toFloat() to bounds.height().toFloat()
        } else if (windowManager != null) {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            metrics.widthPixels.toFloat() to metrics.heightPixels.toFloat()
        } else {
            val metrics = context.resources.displayMetrics
            metrics.widthPixels.toFloat() to metrics.heightPixels.toFloat()
        }
        return if (w > 0f && h > 0f) {
            (maxOf(w, h) / minOf(w, h)).coerceIn(1.25f, 2.60f)
        } else {
            16f / 9f
        }
    }

    fun findHitControl(
        touchX: Float,
        touchY: Float,
        controls: List<ControlPlacement>,
        selectedControl: ControlType,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        effectiveScaleMultiplier: Float,
        densityPx: Float
    ): ControlPlacement? {
        if (canvasWidthPx <= 0f || canvasHeightPx <= 0f || densityPx <= 0f) return null

        val minHalfHitPx = 24f * densityPx
        var bestCandidate: ControlPlacement? = null
        var bestScore = Float.MAX_VALUE

        controls.forEach { placement ->
            if (!placement.visible && placement.type != selectedControl) return@forEach

            val bounds = placement.resolveBoundsPx(
                canvasWidthPx = canvasWidthPx,
                canvasHeightPx = canvasHeightPx,
                density = densityPx,
                scaleMultiplier = effectiveScaleMultiplier
            )
            val hitHalfW = maxOf(bounds.width / 2f, minHalfHitPx)
            val hitHalfH = maxOf(bounds.height / 2f, minHalfHitPx)

            val dx = abs(touchX - bounds.centerX)
            val dy = abs(touchY - bounds.centerY)
            if (dx <= hitHalfW && dy <= hitHalfH) {
                val normalizedDist = hypot(dx / hitHalfW, dy / hitHalfH)
                val areaFactor = (placement.effectiveWidthDp() * placement.effectiveHeightDp()) / 20_000f
                val selectionBonus = if (placement.type == selectedControl) -0.04f else 0f
                val score = normalizedDist + areaFactor + selectionBonus
                if (score < bestScore) {
                    bestScore = score
                    bestCandidate = placement
                }
            }
        }

        return bestCandidate
    }

    /**
     * Moves a placement by a pointer delta, snaps its edges to grid steps, and anchors it to
     * the bottom of the canvas and to the closest horizontal edge.
     */
    fun computeDraggedPlacement(
        start: ControlPlacement,
        totalDeltaXPx: Float,
        totalDeltaYPx: Float,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        densityPx: Float,
        effectiveScaleMultiplier: Float = 1f
    ): ControlPlacement {
        if (canvasWidthPx <= 0f || canvasHeightPx <= 0f || densityPx <= 0f) return start
        val stepPx = GridSnapper.GRID_STEP_DP * densityPx * effectiveScaleMultiplier
        if (stepPx <= 0f) return start

        val bounds = start.resolveBoundsPx(
            canvasWidthPx = canvasWidthPx,
            canvasHeightPx = canvasHeightPx,
            density = densityPx,
            scaleMultiplier = effectiveScaleMultiplier
        )
        val wPx = bounds.width.toFloat()
        val hPx = bounds.height.toFloat()
        val maxLeft = (canvasWidthPx - wPx).coerceAtLeast(0f)
        val maxTop = (canvasHeightPx - hPx).coerceAtLeast(0f)
        val clampedLeft = (bounds.left + totalDeltaXPx).coerceIn(0f, maxLeft)
        val clampedTop = (bounds.top + totalDeltaYPx).coerceIn(0f, maxTop)

        val maxXSteps = floor(maxLeft / stepPx + 1e-4f).toInt().coerceAtLeast(0)
        val maxBottomSteps = floor(maxTop / stepPx + 1e-4f).toInt().coerceAtLeast(0)
        val centerX = clampedLeft + wPx / 2f
        val anchorRight = centerX > canvasWidthPx / 2f
        val xSteps = if (anchorRight) {
            (canvasWidthPx - (clampedLeft + wPx)) / stepPx
        } else {
            clampedLeft / stepPx
        }.roundToInt().coerceIn(0, maxXSteps)
        val bottomSteps = ((canvasHeightPx - (clampedTop + hPx)) / stepPx)
            .roundToInt()
            .coerceIn(0, maxBottomSteps)

        return start.copy(
            xFraction = null,
            yFraction = null,
            anchorRight = anchorRight,
            xSteps = xSteps,
            bottomSteps = bottomSteps
        )
    }
}
