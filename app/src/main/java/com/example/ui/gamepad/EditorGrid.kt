package com.example.ui.gamepad

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.example.model.ControlPlacement
import com.example.model.GridSnapper
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max

/**
 * Grid drawing shared by both layout editors: an always-visible vertical center line, and a
 * screen-wide reveal grid with a radial glow near the pointer. Horizontal lines come from the
 * one continuous bottom-anchored vertical grid, and vertical lines follow the anchor grid of
 * each horizontal third (left, center, right) so the grid covers the whole screen.
 */
object EditorGrid {
    const val REVEAL_SIZE_FACTOR = 1.6f
    const val MIN_REVEAL_STEPS = 6f
    const val CENTER_LINE_ALPHA = 0.36f
    const val GRID_GLOW_ALPHA = 0.62f
    const val GRID_MID_GLOW_FACTOR = 0.45f
    const val GRID_EDGE_ALPHA = 0.14f
}

fun DrawScope.drawEditorCenterLine(
    gridColor: Color,
    strokeWidthPx: Float
) {
    drawLine(
        color = gridColor.copy(alpha = EditorGrid.CENTER_LINE_ALPHA),
        start = Offset(size.width / 2f, 0f),
        end = Offset(size.width / 2f, size.height),
        strokeWidth = strokeWidthPx
    )
}

fun DrawScope.drawDragGrid(
    dragged: ControlPlacement,
    density: Float,
    scaleMultiplier: Float,
    cursor: Offset?,
    gridColor: Color,
    strokeWidthPx: Float
) {
    val stepPx = GridSnapper.GRID_STEP_DP * density * scaleMultiplier
    if (stepPx <= 0f) return
    val bounds = dragged.resolveBoundsPx(
        canvasWidthPx = size.width,
        canvasHeightPx = size.height,
        density = density,
        scaleMultiplier = scaleMultiplier
    )
    if (bounds.width <= 0 || bounds.height <= 0) return

    val glowCenter = cursor ?: Offset(bounds.centerX, bounds.centerY)
    val glowRadius = max(hypot(size.width, size.height), stepPx * EditorGrid.MIN_REVEAL_STEPS)
    val brush = Brush.radialGradient(
        colorStops = arrayOf(
            0f to gridColor.copy(alpha = EditorGrid.GRID_GLOW_ALPHA),
            0.45f to gridColor.copy(
                alpha = EditorGrid.GRID_GLOW_ALPHA * EditorGrid.GRID_MID_GLOW_FACTOR
            ),
            1f to gridColor.copy(alpha = EditorGrid.GRID_EDGE_ALPHA)
        ),
        center = glowCenter,
        radius = glowRadius
    )

    // Vertical grid lines for each horizontal third's anchor grid.
    val firstThird = size.width / 3f
    val secondThird = size.width * 2f / 3f

    // Left third: lines at k * step from the left edge.
    var x = 0f
    while (x <= firstThird + 0.5f) {
        drawLine(
            brush = brush,
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = strokeWidthPx
        )
        x += stepPx
    }

    // Middle third: lines at screen center + k * step.
    val centerStartK = ceil((firstThird - size.width / 2f) / stepPx).toInt()
    val centerEndK = floor((secondThird - size.width / 2f) / stepPx).toInt()
    for (k in centerStartK..centerEndK) {
        val lineX = size.width / 2f + k * stepPx
        if (lineX < firstThird - 0.5f || lineX > secondThird + 0.5f) continue
        drawLine(
            brush = brush,
            start = Offset(lineX, 0f),
            end = Offset(lineX, size.height),
            strokeWidth = strokeWidthPx
        )
    }

    // Right third: lines at screen width - k * step.
    x = size.width
    while (x >= secondThird - 0.5f) {
        drawLine(
            brush = brush,
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = strokeWidthPx
        )
        x -= stepPx
    }

    // Horizontal lines: one continuous grid anchored at the bottom edge, covering the screen.
    var y = size.height
    while (y >= -0.5f) {
        drawLine(
            brush = brush,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = strokeWidthPx
        )
        y -= stepPx
    }
}
