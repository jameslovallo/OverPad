package com.example.ui.gamepad

import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import com.example.model.ControlPixelBounds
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

    private fun windowBoundsPx(context: Context): Pair<Float, Float> {
        val windowManager = context.getSystemService(WindowManager::class.java)
        return if (windowManager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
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
    }

    fun deviceLandscapeAspectRatio(context: Context): Float {
        val (w, h) = windowBoundsPx(context)
        return if (w > 0f && h > 0f) {
            (maxOf(w, h) / minOf(w, h)).coerceIn(1.25f, 2.60f)
        } else {
            16f / 9f
        }
    }

    /**
     * Scale for an in-app preview canvas so controls keep the same size they have on the
     * real landscape overlay. The canvas fits within the device landscape screen bounds.
     */
    fun editorPreviewScale(
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        screenWidthPx: Float,
        screenHeightPx: Float
    ): Float {
        if (
            canvasWidthPx <= 0f ||
            canvasHeightPx <= 0f ||
            screenWidthPx <= 0f ||
            screenHeightPx <= 0f
        ) {
            return 1f
        }
        val screenLandscapeWidth = maxOf(screenWidthPx, screenHeightPx)
        val screenLandscapeHeight = minOf(screenWidthPx, screenHeightPx)
        val widthRatio = canvasWidthPx / screenLandscapeWidth
        val heightRatio = canvasHeightPx / screenLandscapeHeight
        return minOf(widthRatio, heightRatio).coerceIn(0.1f, 1f)
    }

    fun editorPreviewScale(
        context: Context,
        canvasWidthPx: Float,
        canvasHeightPx: Float
    ): Float {
        val (screenW, screenH) = windowBoundsPx(context)
        return editorPreviewScale(canvasWidthPx, canvasHeightPx, screenW, screenH)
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

    private enum class HorizontalAnchor { LEFT, RIGHT, CENTER }
    private enum class VerticalAnchor { BOTTOM, TOP, CENTER }

    /**
     * Moves a whole temporary group by the same grid-snapped pixel delta as its dragged
     * leader. Every member is translated by the exact same pixel offset so spacing is
     * kept even when members are anchored to the screen center, which uses its own grid.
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
        if (starts.isEmpty()) return emptyMap()
        if (canvasWidthPx <= 0f || canvasHeightPx <= 0f || densityPx <= 0f) return emptyMap()
        val leaderStart = starts.firstOrNull { it.type == leaderType } ?: return emptyMap()
        val startBoundsByType = LinkedHashMap<ControlType, ControlPixelBounds>()
        starts.forEach { placement ->
            startBoundsByType[placement.type] = placement.resolveBoundsPx(
                canvasWidthPx = canvasWidthPx,
                canvasHeightPx = canvasHeightPx,
                density = densityPx,
                scaleMultiplier = effectiveScaleMultiplier
            )
        }
        val allStartBounds = startBoundsByType.values
        val minLeft = allStartBounds.minOf { it.left }
        val maxRight = allStartBounds.maxOf { it.left + it.width }
        val minTop = allStartBounds.minOf { it.top }
        val maxBottom = allStartBounds.maxOf { it.top + it.height }
        val minDx = -minLeft.toFloat()
        val maxDx = (canvasWidthPx - maxRight).coerceAtLeast(minDx)
        val minDy = -minTop.toFloat()
        val maxDy = (canvasHeightPx - maxBottom).coerceAtLeast(minDy)

        val requestedDx = totalDeltaXPx.coerceIn(minDx, maxDx)
        val requestedDy = totalDeltaYPx.coerceIn(minDy, maxDy)
        val leaderSnapped = computeDraggedPlacement(
            start = leaderStart,
            totalDeltaXPx = requestedDx,
            totalDeltaYPx = requestedDy,
            canvasWidthPx = canvasWidthPx,
            canvasHeightPx = canvasHeightPx,
            densityPx = densityPx,
            effectiveScaleMultiplier = effectiveScaleMultiplier,
            neighbors = starts.filter { it.type != leaderType }
        )
        val leaderStartBounds = startBoundsByType.getValue(leaderType)
        val leaderNewBounds = leaderSnapped.resolveBoundsPx(
            canvasWidthPx = canvasWidthPx,
            canvasHeightPx = canvasHeightPx,
            density = densityPx,
            scaleMultiplier = effectiveScaleMultiplier
        )
        val appliedDx = (leaderNewBounds.left - leaderStartBounds.left)
            .toFloat()
            .coerceIn(minDx, maxDx)
        val appliedDy = (leaderNewBounds.top - leaderStartBounds.top)
            .toFloat()
            .coerceIn(minDy, maxDy)
        val leaderFinal = placementForTranslatedBounds(
            start = leaderStart,
            widthPx = leaderStartBounds.width,
            heightPx = leaderStartBounds.height,
            targetLeft = leaderStartBounds.left + appliedDx.roundToInt(),
            targetTop = leaderStartBounds.top + appliedDy.roundToInt(),
            canvasWidthPx = canvasWidthPx,
            canvasHeightPx = canvasHeightPx,
            densityPx = densityPx,
            effectiveScaleMultiplier = effectiveScaleMultiplier
        )
        val result = LinkedHashMap<ControlType, ControlPlacement>()
        result[leaderType] = leaderFinal
        starts.forEach { placement ->
            if (placement.type != leaderType) {
                val startBounds = startBoundsByType.getValue(placement.type)
                result[placement.type] = placementForTranslatedBounds(
                    start = placement,
                    widthPx = startBounds.width,
                    heightPx = startBounds.height,
                    targetLeft = startBounds.left + appliedDx.roundToInt(),
                    targetTop = startBounds.top + appliedDy.roundToInt(),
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
     * Encodes an exact pixel position back into a placement. The original anchor is kept
     * when it can represent the target; otherwise the closest exact anchor is used so the
     * control lands on the requested pixel without another snap.
     */
    private fun placementForTranslatedBounds(
        start: ControlPlacement,
        widthPx: Int,
        heightPx: Int,
        targetLeft: Int,
        targetTop: Int,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        densityPx: Float,
        effectiveScaleMultiplier: Float
    ): ControlPlacement {
        val stepPx = GridSnapper.GRID_STEP_DP * densityPx * effectiveScaleMultiplier
        if (stepPx <= 0f) return start
        val originalX = when {
            start.anchorCenterX -> HorizontalAnchor.CENTER
            start.anchorRight -> HorizontalAnchor.RIGHT
            else -> HorizontalAnchor.LEFT
        }
        val originalY = when {
            start.anchorCenterY -> VerticalAnchor.CENTER
            start.anchorTop -> VerticalAnchor.TOP
            else -> VerticalAnchor.BOTTOM
        }
        val xOrder = listOf(originalX) + HorizontalAnchor.entries.filter { it != originalX }
        val yOrder = listOf(originalY) + VerticalAnchor.entries.filter { it != originalY }
        var best: ControlPlacement? = null
        var bestError = Int.MAX_VALUE

        xOrder.forEach { xAnchor ->
            val xSteps = when (xAnchor) {
                HorizontalAnchor.LEFT -> (targetLeft / stepPx).roundToInt()
                HorizontalAnchor.RIGHT -> ((canvasWidthPx - (targetLeft + widthPx)) / stepPx).roundToInt()
                HorizontalAnchor.CENTER -> (
                    (targetLeft + widthPx / 2f - canvasWidthPx / 2f) / stepPx
                ).roundToInt()
            }
            yOrder.forEach { yAnchor ->
                val verticalSteps = when (yAnchor) {
                    VerticalAnchor.BOTTOM -> ((canvasHeightPx - (targetTop + heightPx)) / stepPx).roundToInt()
                    VerticalAnchor.TOP -> (targetTop / stepPx).roundToInt()
                    VerticalAnchor.CENTER -> (
                        (targetTop + heightPx / 2f - canvasHeightPx / 2f) / stepPx
                    ).roundToInt()
                }
                val candidate = start.copy(
                    xFraction = null,
                    yFraction = null,
                    anchorRight = xAnchor == HorizontalAnchor.RIGHT,
                    anchorCenterX = xAnchor == HorizontalAnchor.CENTER,
                    anchorTop = yAnchor == VerticalAnchor.TOP,
                    anchorCenterY = yAnchor == VerticalAnchor.CENTER,
                    xSteps = xSteps,
                    bottomSteps = verticalSteps
                )
                val bounds = candidate.resolveBoundsPx(
                    canvasWidthPx = canvasWidthPx,
                    canvasHeightPx = canvasHeightPx,
                    density = densityPx,
                    scaleMultiplier = effectiveScaleMultiplier
                )
                val error = abs(bounds.left - targetLeft) + abs(bounds.top - targetTop)
                if (error < bestError) {
                    bestError = error
                    best = candidate
                    if (error == 0) return best
                }
            }
        }
        return best ?: start
    }

    private fun sharesVerticalEdge(a: ControlPixelBounds, b: ControlPixelBounds, tolerancePx: Float = 2f): Boolean {
        val overlap = minOf(a.top + a.height, b.top + b.height) - maxOf(a.top, b.top)
        if (overlap <= tolerancePx) return false
        return abs(a.left - (b.left + b.width)) <= tolerancePx ||
            abs(b.left - (a.left + a.width)) <= tolerancePx
    }

    private fun sharesHorizontalEdge(a: ControlPixelBounds, b: ControlPixelBounds, tolerancePx: Float = 2f): Boolean {
        val overlap = minOf(a.left + a.width, b.left + b.width) - maxOf(a.left, b.left)
        if (overlap <= tolerancePx) return false
        return abs(a.top - (b.top + b.height)) <= tolerancePx ||
            abs(b.top - (a.top + a.height)) <= tolerancePx
    }

    /**
     * Moves a placement by a pointer delta, snaps its edges to grid steps, and anchors it to
     * the closest horizontal edge, the nearest vertical edge (bottom or top), or the screen
     * center when the control is dragged near the center line. Center offsets are signed:
     * positive moves right and down from the center. A control can also stay on a center
     * grid away from the center line when that grid lines up flush with a neighbor.
     */
    fun computeDraggedPlacement(
        start: ControlPlacement,
        totalDeltaXPx: Float,
        totalDeltaYPx: Float,
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        densityPx: Float,
        effectiveScaleMultiplier: Float = 1f,
        neighbors: List<ControlPlacement> = emptyList()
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
        val neighborBounds = if (neighbors.isEmpty()) {
            emptyList()
        } else {
            neighbors
                .filter { it.type != start.type }
                .map {
                    it.resolveBoundsPx(
                        canvasWidthPx = canvasWidthPx,
                        canvasHeightPx = canvasHeightPx,
                        density = densityPx,
                        scaleMultiplier = effectiveScaleMultiplier
                    )
                }
        }

        val centerAnchorRadiusPx = GridSnapper.CENTER_ANCHOR_RADIUS_STEPS * stepPx
        val centerSnapRadiusPx = GridSnapper.CENTER_SNAP_RADIUS_STEPS * stepPx
        val maxCenterXSteps = floor(maxLeft / (2f * stepPx) + 1e-4f).toInt().coerceAtLeast(0)
        val maxCenterYSteps = floor(maxTop / (2f * stepPx) + 1e-4f).toInt().coerceAtLeast(0)

        val centerX = clampedLeft + wPx / 2f
        val offsetXFromCenter = centerX - canvasWidthPx / 2f
        val centerXSteps = if (abs(offsetXFromCenter) <= centerSnapRadiusPx) {
            0
        } else {
            (offsetXFromCenter / stepPx)
                .roundToInt()
                .coerceIn(-maxCenterXSteps, maxCenterXSteps)
        }
        val centerXCandidate = ControlPixelBounds(
            left = (canvasWidthPx / 2f + centerXSteps * stepPx - wPx / 2f).roundToInt(),
            top = clampedTop.roundToInt(),
            width = wPx.roundToInt(),
            height = hPx.roundToInt()
        )
        val centerXAttachesByEdge = neighborBounds.any { neighbor ->
            sharesVerticalEdge(centerXCandidate, neighbor)
        }
        val anchorCenterX = abs(offsetXFromCenter) <= centerAnchorRadiusPx || centerXAttachesByEdge
        val anchorRight: Boolean
        val xSteps: Int
        if (anchorCenterX) {
            anchorRight = false
            xSteps = centerXSteps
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
        val centerYSteps = if (abs(offsetYFromCenter) <= centerSnapRadiusPx) {
            0
        } else {
            (offsetYFromCenter / stepPx)
                .roundToInt()
                .coerceIn(-maxCenterYSteps, maxCenterYSteps)
        }
        val centerYCandidate = ControlPixelBounds(
            left = clampedLeft.roundToInt(),
            top = (canvasHeightPx / 2f + centerYSteps * stepPx - hPx / 2f).roundToInt(),
            width = wPx.roundToInt(),
            height = hPx.roundToInt()
        )
        val centerYAttachesByEdge = neighborBounds.any { neighbor ->
            sharesHorizontalEdge(centerYCandidate, neighbor)
        }
        val anchorCenterY = abs(offsetYFromCenter) <= centerAnchorRadiusPx || centerYAttachesByEdge
        val anchorTop: Boolean
        val verticalSteps: Int
        if (anchorCenterY) {
            anchorTop = false
            verticalSteps = centerYSteps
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
