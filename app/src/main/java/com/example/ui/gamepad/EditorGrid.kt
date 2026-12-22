package com.example.ui.gamepad

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.example.model.ControlPlacement
import com.example.model.GridSnapper
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/**
 * Grid drawing shared by both layout editors: an always-visible vertical center line, and a
 * local reveal grid around the dragged control with a radial glow near the pointer.
 */
object EditorGrid {
    const val REVEAL_SIZE_FACTOR = 1.6f
    const val MIN_REVEAL_STEPS = 6f
    const val CENTER_LINE_ALPHA = 0.36f
    const val GRID_GLOW_ALPHA = 0.62f
    const val GRID_MID_GLOW_FACTOR = 0.45f
    const val GRID_EDGE_ALPHA = 0f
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

    val centerX = bounds.centerX
    val centerY = bounds.centerY
    val baseReveal = max(bounds.width, bounds.height) * EditorGrid.REVEAL_SIZE_FACTOR
    val revealRadius = max(baseReveal, stepPx * EditorGrid.MIN_REVEAL_STEPS)
        .coerceAtMost(max(size.width, size.height))
    val areaLeft = (centerX - revealRadius).coerceIn(0f, size.width)
    val areaRight = (centerX + revealRadius).coerceIn(0f, size.width)
    val areaTop = (centerY - revealRadius).coerceIn(0f, size.height)
    val areaBottom = (centerY + revealRadius).coerceIn(0f, size.height)
    if (areaRight <= areaLeft || areaBottom <= areaTop) return

    val glowCenter = cursor ?: Offset(centerX, centerY)
    val brush = Brush.radialGradient(
        colorStops = arrayOf(
            0f to gridColor.copy(alpha = EditorGrid.GRID_GLOW_ALPHA),
            0.45f to gridColor.copy(
                alpha = EditorGrid.GRID_GLOW_ALPHA * EditorGrid.GRID_MID_GLOW_FACTOR
            ),
            1f to gridColor.copy(alpha = EditorGrid.GRID_EDGE_ALPHA)
        ),
        center = glowCenter,
        radius = revealRadius
    )

    val xOrigin = when {
        dragged.anchorCenterX -> size.width / 2f
        dragged.anchorRight -> size.width
        else -> 0f
    }
    val xSign = if (!dragged.anchorCenterX && dragged.anchorRight) -1f else 1f
    val xK1 = (areaLeft - xOrigin) / (xSign * stepPx)
    val xK2 = (areaRight - xOrigin) / (xSign * stepPx)
    val xStartK = floor(minOf(xK1, xK2)).toInt() - 1
    val xEndK = ceil(maxOf(xK1, xK2)).toInt() + 1
    for (k in xStartK..xEndK) {
        val x = xOrigin + xSign * k * stepPx
        if (x < areaLeft - 0.5f || x > areaRight + 0.5f) continue
        drawLine(
            brush = brush,
            start = Offset(x, areaTop),
            end = Offset(x, areaBottom),
            strokeWidth = strokeWidthPx
        )
    }

    val yOrigin = when {
        dragged.anchorCenterY -> size.height / 2f
        dragged.anchorTop -> 0f
        else -> size.height
    }
    val ySign = if (!dragged.anchorCenterY && !dragged.anchorTop) -1f else 1f
    val yK1 = (areaTop - yOrigin) / (ySign * stepPx)
    val yK2 = (areaBottom - yOrigin) / (ySign * stepPx)
    val yStartK = floor(minOf(yK1, yK2)).toInt() - 1
    val yEndK = ceil(maxOf(yK1, yK2)).toInt() + 1
    for (k in yStartK..yEndK) {
        val y = yOrigin + ySign * k * stepPx
        if (y < areaTop - 0.5f || y > areaBottom + 0.5f) continue
        drawLine(
            brush = brush,
            start = Offset(areaLeft, y),
            end = Offset(areaRight, y),
            strokeWidth = strokeWidthPx
        )
    }
}
