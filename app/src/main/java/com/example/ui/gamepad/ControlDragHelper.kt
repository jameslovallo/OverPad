package com.example.ui.gamepad

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import com.example.model.ControlPlacement
import com.example.model.ControlType
import com.example.model.GridSnapper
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

    /** Axis-aligned rectangle described by two drag points. */
    data class SelectionRect(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    ) {
        companion object {
            fun fromPoints(x1: Float, y1: Float, x2: Float, y2: Float): SelectionRect =
                SelectionRect(
                    left = minOf(x1, x2),
                    top = minOf(y1, y2),
                    right = maxOf(x1, x2),
                    bottom = maxOf(y1, y2)
                )
        }
    }

    /** Returns visible controls whose bounds overlap the marquee rectangle. */
    fun marqueeHitControls(
        rect: SelectionRect,
        controls: List<ControlPlacement>,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        effectiveScaleMultiplier: Float = 1f,
        densityPx: Float
    ): List<ControlPlacement> {
        if (canvasWidthPx <= 0f || canvasHeightPx <= 0f || densityPx <= 0f) return emptyList()
        if (rect.right <= rect.left || rect.bottom <= rect.top) return emptyList()
        return controls.filter { placement ->
            if (!placement.visible) return@filter false
            val bounds = placement.resolveBoundsPx(
                canvasWidthPx = canvasWidthPx,
                canvasHeightPx = canvasHeightPx,
                density = densityPx,
                scaleMultiplier = effectiveScaleMultiplier
            )
            bounds.left < rect.right &&
                bounds.left + bounds.width > rect.left &&
                bounds.top < rect.bottom &&
                bounds.top + bounds.height > rect.top
        }
    }

    /**
     * Moves a whole temporary group by the same grid-snapped pixel delta as its dragged
     * leader. Each member keeps its spacing and is still clamped to the canvas.
     */
    fun computeGroupDraggedPlacements(
        starts: List<ControlPlacement>,
        leaderType: ControlType,
        totalDeltaXPx: Float,
        totalDeltaYPx: Float,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        densityPx: Float,
        effectiveScaleMultiplier: Float = 1f
    ): Map<ControlType, ControlPlacement> {
        val leaderStart = starts.firstOrNull { it.type == leaderType } ?: return emptyMap()
        val leaderSnapped = computeDraggedPlacement(
            start = leaderStart,
            totalDeltaXPx = totalDeltaXPx,
            totalDeltaYPx = totalDeltaYPx,
            canvasWidthPx = canvasWidthPx,
            canvasHeightPx = canvasHeightPx,
            densityPx = densityPx,
            effectiveScaleMultiplier = effectiveScaleMultiplier
        )
        val leaderStartBounds = leaderStart.resolveBoundsPx(
            canvasWidthPx = canvasWidthPx,
            canvasHeightPx = canvasHeightPx,
            density = densityPx,
            scaleMultiplier = effectiveScaleMultiplier
        )
        val leaderNewBounds = leaderSnapped.resolveBoundsPx(
            canvasWidthPx = canvasWidthPx,
            canvasHeightPx = canvasHeightPx,
            density = densityPx,
            scaleMultiplier = effectiveScaleMultiplier
        )
        val appliedDx = (leaderNewBounds.left - leaderStartBounds.left).toFloat()
        val appliedDy = (leaderNewBounds.top - leaderStartBounds.top).toFloat()
        val result = LinkedHashMap<ControlType, ControlPlacement>()
        result[leaderType] = leaderSnapped
        starts.forEach { placement ->
            if (placement.type != leaderType) {
                result[placement.type] = computeDraggedPlacement(
                    start = placement,
                    totalDeltaXPx = appliedDx,
                    totalDeltaYPx = appliedDy,
                    canvasWidthPx = canvasWidthPx,
                    canvasHeightPx = canvasHeightPx,
                    densityPx = densityPx,
                    effectiveScaleMultiplier = effectiveScaleMultiplier
                )
            }
        }
        return result
    }

    /**
     * Moves a placement by a pointer delta, snaps its edges to grid steps, and anchors it to
     * the closest horizontal edge, the nearest vertical edge (bottom or top), or the screen
     * center when the control is dragged near the center line. Center offsets are signed:
     * positive moves right and down from the center.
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

        val centerAnchorRadiusPx = GridSnapper.CENTER_ANCHOR_RADIUS_STEPS * stepPx
        val centerSnapRadiusPx = GridSnapper.CENTER_SNAP_RADIUS_STEPS * stepPx
        val maxCenterXSteps = floor(maxLeft / (2f * stepPx) + 1e-4f).toInt().coerceAtLeast(0)
        val maxCenterYSteps = floor(maxTop / (2f * stepPx) + 1e-4f).toInt().coerceAtLeast(0)

        val centerX = clampedLeft + wPx / 2f
        val offsetXFromCenter = centerX - canvasWidthPx / 2f
        val anchorCenterX = abs(offsetXFromCenter) <= centerAnchorRadiusPx
        val anchorRight: Boolean
        val xSteps: Int
        if (anchorCenterX) {
            anchorRight = false
            xSteps = if (abs(offsetXFromCenter) <= centerSnapRadiusPx) {
                0
            } else {
                (offsetXFromCenter / stepPx)
                    .roundToInt()
                    .coerceIn(-maxCenterXSteps, maxCenterXSteps)
            }
        } else {
            anchorRight = centerX > canvasWidthPx / 2f
            val maxXSteps = floor(maxLeft / stepPx + 1e-4f).toInt().coerceAtLeast(0)
            xSteps = if (anchorRight) {
                (canvasWidthPx - (clampedLeft + wPx)) / stepPx
            } else {
                clampedLeft / stepPx
            }.roundToInt().coerceIn(0, maxXSteps)
        }

        val centerY = clampedTop + hPx / 2f
        val offsetYFromCenter = centerY - canvasHeightPx / 2f
        val anchorCenterY = abs(offsetYFromCenter) <= centerAnchorRadiusPx
        val anchorTop: Boolean
        val verticalSteps: Int
        if (anchorCenterY) {
            anchorTop = false
            verticalSteps = if (abs(offsetYFromCenter) <= centerSnapRadiusPx) {
                0
            } else {
                (offsetYFromCenter / stepPx)
                    .roundToInt()
                    .coerceIn(-maxCenterYSteps, maxCenterYSteps)
            }
        } else {
            anchorTop = centerY < canvasHeightPx / 2f
            val maxVerticalSteps = floor(maxTop / stepPx + 1e-4f).toInt().coerceAtLeast(0)
            verticalSteps = if (anchorTop) {
                clampedTop / stepPx
            } else {
                (canvasHeightPx - (clampedTop + hPx)) / stepPx
            }.roundToInt().coerceIn(0, maxVerticalSteps)
        }

        return start.copy(
            xFraction = null,
            yFraction = null,
            anchorRight = anchorRight,
            anchorTop = anchorTop,
            anchorCenterX = anchorCenterX,
            anchorCenterY = anchorCenterY,
            xSteps = xSteps,
            bottomSteps = verticalSteps
        )
    }
}
