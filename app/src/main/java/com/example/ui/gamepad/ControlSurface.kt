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
import androidx.compose.ui.unit.dp
import com.example.model.ButtonShape
import com.example.model.ControlEdgeFlush
import kotlin.math.min

/** Single border thickness shared by every gamepad control, in every state and group. */
internal val ControlBorderWidth: Dp = 1.5.dp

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
 * The path is inset by [inset] so a centered stroke fits inside the control bounds.
 */
internal fun buildDockedBorderPath(
    width: Float,
    height: Float,
    radii: FloatArray,
    flush: ControlEdgeFlush,
    inset: Float = 0f
): Path {
    val rTL = radii[0]
    val rTR = radii[1]
    val rBR = radii[2]
    val rBL = radii[3]
    val left = inset
    val top = inset
    val right = width - inset
    val bottom = height - inset
    val path = Path()
    var contourOpen = false

    fun beginContour(x: Float, y: Float) {
        if (!contourOpen) {
            path.moveTo(x, y)
            contourOpen = true
        }
    }

    if (!flush.top) {
        beginContour(left + rTL, top)
        path.lineTo(right - rTR, top)
    }
    if (rTR > 0f) {
        beginContour(right - rTR, top)
        path.arcTo(Rect(right - 2f * rTR, top, right, top + 2f * rTR), -90f, 90f, false)
    }
    if (!flush.right) {
        beginContour(right, top + rTR)
        path.lineTo(right, bottom - rBR)
    }
    if (rBR > 0f) {
        beginContour(right, bottom - rBR)
        path.arcTo(Rect(right - 2f * rBR, bottom - 2f * rBR, right, bottom), 0f, 90f, false)
    }
    if (!flush.bottom) {
        beginContour(right - rBR, bottom)
        path.lineTo(left + rBL, bottom)
    }
    if (rBL > 0f) {
        beginContour(left + rBL, bottom)
        path.arcTo(Rect(left, bottom - 2f * rBL, left + 2f * rBL, bottom), 90f, 90f, false)
    }
    if (!flush.left) {
        beginContour(left, bottom - rBL)
        path.lineTo(left, top + rTL)
    }
    if (rTL > 0f) {
        beginContour(left, top + rTL)
        path.arcTo(Rect(left, top, left + 2f * rTL, top + 2f * rTL), 180f, 90f, false)
    }
    return path
}

/**
 * Draws a control background and border. Borders and corner radii on docked screen edges
 * are dropped so the control reads as attached to that edge. The border is stroked fully
 * inside the control bounds so neighbors and screen edges cannot clip it.
 */
internal fun Modifier.controlSurface(
    backgroundColor: Color,
    borderWidth: Dp = ControlBorderWidth,
    borderColor: Color,
    baseShape: ButtonShape,
    flush: ControlEdgeFlush
): Modifier = drawWithCache {
    val radii = controlCornerRadii(size.width, size.height, baseShape, flush)
    val fill = Path().apply { addRoundRect(roundedRect(size.width, size.height, radii)) }
    val strokePx = borderWidth.toPx()
    val inset = strokePx / 2f
    val borderRadii = FloatArray(radii.size) { index ->
        if (radii[index] > 0f) (radii[index] - inset).coerceAtLeast(0f) else 0f
    }
    val border = buildDockedBorderPath(size.width, size.height, borderRadii, flush, inset)
    onDrawBehind {
        drawPath(fill, color = backgroundColor)
        if (strokePx > 0f) {
            drawPath(border, color = borderColor, style = Stroke(width = strokePx))
        }
    }
}
