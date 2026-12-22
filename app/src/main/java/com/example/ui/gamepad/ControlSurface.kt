package com.example.ui.gamepad

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import com.example.model.ButtonShape
import com.example.model.ControlEdgeFlush
import kotlin.math.min

internal fun controlCornerFraction(shape: ButtonShape): Float = when (shape) {
    ButtonShape.CIRCLE -> 0.5f
    ButtonShape.ROUNDED -> 0.24f
    ButtonShape.PILL -> 0.5f
    ButtonShape.SQUARE -> 0.06f
}

/**
 * Corner radii in pixels for a control of the given size. Any corner that touches a screen
 * edge the control is docked to becomes square.
 */
internal fun controlCornerRadii(
    width: Float,
    height: Float,
    shape: ButtonShape,
    flush: ControlEdgeFlush
): FloatArray {
    val base = min(width, height).coerceAtLeast(0f) * controlCornerFraction(shape)
    return floatArrayOf(
        if (flush.left || flush.top) 0f else base,
        if (flush.right || flush.top) 0f else base,
        if (flush.right || flush.bottom) 0f else base,
        if (flush.left || flush.bottom) 0f else base
    )
}

/** Shape that squares off the corners touching a docked screen edge. */
class DockedControlShape(
    private val baseShape: ButtonShape,
    private val flush: ControlEdgeFlush
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val radii = controlCornerRadii(size.width, size.height, baseShape, flush)
        val path = Path().apply {
            addRoundRect(roundedRect(size.width, size.height, radii))
        }
        return Outline.Generic(path)
    }
}

private fun roundedRect(width: Float, height: Float, radii: FloatArray): RoundRect =
    RoundRect(
        rect = Rect(0f, 0f, width, height),
        topLeft = CornerRadius(radii[0]),
        topRight = CornerRadius(radii[1]),
        bottomRight = CornerRadius(radii[2]),
        bottomLeft = CornerRadius(radii[3])
    )

/**
 * Outline path for a rounded rectangle that skips straight edges docked to a screen edge.
 * Corners touching a docked edge have a zero radius, so their curves are skipped too.
 */
internal fun buildDockedBorderPath(
    width: Float,
    height: Float,
    radii: FloatArray,
    flush: ControlEdgeFlush
): Path {
    val rTL = radii[0]
    val rTR = radii[1]
    val rBR = radii[2]
    val rBL = radii[3]
    val path = Path()

    if (!flush.top) {
        path.moveTo(rTL, 0f)
        path.lineTo(width - rTR, 0f)
    }
    if (rTR > 0f) {
        path.moveTo(width - rTR, 0f)
        path.arcTo(Rect(width - 2f * rTR, 0f, width, 2f * rTR), -90f, 90f, false)
    }
    if (!flush.right) {
        path.moveTo(width, rTR)
        path.lineTo(width, height - rBR)
    }
    if (rBR > 0f) {
        path.moveTo(width, height - rBR)
        path.arcTo(Rect(width - 2f * rBR, height - 2f * rBR, width, height), 0f, 90f, false)
    }
    if (!flush.bottom) {
        path.moveTo(width - rBR, height)
        path.lineTo(rBL, height)
    }
    if (rBL > 0f) {
        path.moveTo(rBL, height)
        path.arcTo(Rect(0f, height - 2f * rBL, 2f * rBL, height), 90f, 90f, false)
    }
    if (!flush.left) {
        path.moveTo(0f, height - rBL)
        path.lineTo(0f, rTL)
    }
    if (rTL > 0f) {
        path.moveTo(0f, rTL)
        path.arcTo(Rect(0f, 0f, 2f * rTL, 2f * rTL), 180f, 90f, false)
    }
    return path
}

/**
 * Draws a control background and border. Borders and corner radii on docked screen edges
 * are dropped so the control reads as attached to that edge.
 */
internal fun Modifier.controlSurface(
    backgroundColor: Color,
    borderWidth: Dp,
    borderColor: Color,
    baseShape: ButtonShape,
    flush: ControlEdgeFlush
): Modifier = drawWithCache {
    val radii = controlCornerRadii(size.width, size.height, baseShape, flush)
    val fill = Path().apply { addRoundRect(roundedRect(size.width, size.height, radii)) }
    val strokePx = borderWidth.toPx()
    val border = buildDockedBorderPath(size.width, size.height, radii, flush)
    onDrawBehind {
        drawPath(fill, color = backgroundColor)
        if (strokePx > 0f) {
            drawPath(border, color = borderColor, style = Stroke(width = strokePx))
        }
    }
}
