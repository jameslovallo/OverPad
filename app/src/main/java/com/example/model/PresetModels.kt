package com.example.model

import com.example.xinput.TouchMouseLookFilter
import com.squareup.moshi.JsonClass
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

enum class PresetCategory(val label: String) {
    FPS("FPS"),
    CONSOLE("XBOX"),
    ACTION("Action / Arena"),
    RETRO("Retro 2D"),
    CUSTOM("Custom")
}

data class ControlPixelBounds(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
) {
    val centerX: Float get() = left + width / 2f
    val centerY: Float get() = top + height / 2f
}

/** Which sides of a control sit flush against the screen edge. */
data class ControlEdgeFlush(
    val left: Boolean = false,
    val right: Boolean = false,
    val top: Boolean = false,
    val bottom: Boolean = false,
    /** True when at least one edge is shared with a neighboring control. */
    val grouped: Boolean = false
) {
    val any: Boolean get() = left || right || top || bottom

    companion object {
        val NONE = ControlEdgeFlush()

        fun fromBounds(
            bounds: ControlPixelBounds,
            canvasWidthPx: Float,
            canvasHeightPx: Float,
            tolerancePx: Float = 1f
        ): ControlEdgeFlush {
            if (
                canvasWidthPx <= 0f ||
                canvasHeightPx <= 0f ||
                bounds.width <= 0 ||
                bounds.height <= 0
            ) {
                return NONE
            }
            return ControlEdgeFlush(
                left = bounds.left <= tolerancePx,
                right = bounds.left + bounds.width >= canvasWidthPx - tolerancePx,
                top = bounds.top <= tolerancePx,
                bottom = bounds.top + bounds.height >= canvasHeightPx - tolerancePx
            )
        }

        /**
         * Flush edges for one control: sides on a canvas edge, plus sides that touch
         * another control along a shared edge, even when the shapes or sizes differ.
         */
        fun between(
            bounds: ControlPixelBounds,
            canvasWidthPx: Float,
            canvasHeightPx: Float,
            neighbors: List<ControlPixelBounds>,
            tolerancePx: Float = 1f
        ): ControlEdgeFlush {
            val screen = fromBounds(bounds, canvasWidthPx, canvasHeightPx, tolerancePx)
            if (bounds.width <= 0 || bounds.height <= 0) return screen
            val right = bounds.left + bounds.width
            val bottom = bounds.top + bounds.height
            var left = screen.left
            var rightFlush = screen.right
            var top = screen.top
            var bottomFlush = screen.bottom
            var grouped = false

            neighbors.forEach { other ->
                if (other === bounds) return@forEach
                if (other.width <= 0 || other.height <= 0) return@forEach
                val otherRight = other.left + other.width
                val otherBottom = other.top + other.height
                val verticalOverlap = minOf(bottom, otherBottom) - maxOf(bounds.top, other.top) > tolerancePx
                val horizontalOverlap = minOf(right, otherRight) - maxOf(bounds.left, other.left) > tolerancePx
                if (verticalOverlap) {
                    if (abs(bounds.left - otherRight) <= tolerancePx) {
                        left = true
                        grouped = true
                    }
                    if (abs(other.left - right) <= tolerancePx) {
                        rightFlush = true
                        grouped = true
                    }
                }
                if (horizontalOverlap) {
                    if (abs(bounds.top - otherBottom) <= tolerancePx) {
                        top = true
                        grouped = true
                    }
                    if (abs(other.top - bottom) <= tolerancePx) {
                        bottomFlush = true
                        grouped = true
                    }
                }
            }
            return ControlEdgeFlush(
                left = left,
                right = rightFlush,
                top = top,
                bottom = bottomFlush,
                grouped = grouped
            )
        }
    }
}

@JsonClass(generateAdapter = true)
data class ControlPlacement(
    val type: ControlType,
    val anchorRight: Boolean = false,
    val anchorCenterX: Boolean = false,
    // Grid-step offset from the active horizontal anchor (left, right, or center third).
    val xSteps: Int = 0,
    // Grid-step offset from the bottom edge on the one continuous vertical grid.
    val bottomSteps: Int = 0,
    val scale: Float = GridSnapper.DEFAULT_SCALE,
    val visible: Boolean = true,
    val shape: ButtonShape? = null,
    val toggleable: Boolean = false,
    val adsButton: ControlType? = null,
    // Button pressed when this stick area is double-tapped, and how long it stays pressed.
    val doubleTapButton: ControlType? = null,
    val doubleTapMode: StickDoubleTapMode = StickDoubleTapMode.PRESS_ONCE,
    val icon: ControlIcon? = null,
    val icon2: ControlIcon? = null,
    val icon3: ControlIcon? = null,
    val icon4: ControlIcon? = null,
    val dpadUpIcon: ControlIcon? = null,
    val dpadUpIcon2: ControlIcon? = null,
    val dpadDownIcon: ControlIcon? = null,
    val dpadDownIcon2: ControlIcon? = null,
    val dpadLeftIcon: ControlIcon? = null,
    val dpadLeftIcon2: ControlIcon? = null,
    val dpadRightIcon: ControlIcon? = null,
    val dpadRightIcon2: ControlIcon? = null
) {
    fun resolvedShape(): ButtonShape =
        if (type.supportsShape) (shape ?: type.defaultShape) else type.defaultShape

    fun sizeSteps(): Int = GridSnapper.controlSizeSteps(scale)

    fun widthSteps(): Int {
        val height = sizeSteps()
        return if (type.supportsShape && resolvedShape() == ButtonShape.PILL) {
            GridSnapper.pillWidthSteps(height)
        } else {
            height
        }
    }

    fun effectiveHeightDp(): Float = sizeSteps() * GridSnapper.GRID_STEP_DP

    fun effectiveWidthDp(): Float = widthSteps() * GridSnapper.GRID_STEP_DP

    /**
     * Screen-space bounds for this placement. Horizontal offsets are anchored to the left edge,
     * right edge, or screen center according to the horizontal third the control occupies.
     * Vertical offsets use one continuous bottom-anchored grid so every row on the screen lines
     * up across the vertical center without a seam. Center offsets are signed: positive moves
     * right from the center.
     */
    fun resolveBoundsPx(
        canvasWidthPx: Float,
        canvasHeightPx: Float,
        density: Float,
        scaleMultiplier: Float = 1f
    ): ControlPixelBounds {
        if (canvasWidthPx <= 0f || canvasHeightPx <= 0f || density <= 0f || scaleMultiplier <= 0f) {
            return ControlPixelBounds(0, 0, 0, 0)
        }
        val stepPx = GridSnapper.GRID_STEP_DP * density * scaleMultiplier
        if (stepPx <= 0f) return ControlPixelBounds(0, 0, 0, 0)
        val widthPx = effectiveWidthDp() * density * scaleMultiplier
        val heightPx = effectiveHeightDp() * density * scaleMultiplier
        val widthSteps = widthPx / stepPx
        val heightSteps = heightPx / stepPx

        val maxLeft = (canvasWidthPx - widthPx).coerceAtLeast(0f)
        val maxTop = (canvasHeightPx - heightPx).coerceAtLeast(0f)
        val maxXSteps = floor(maxLeft / stepPx + 1e-4f).toInt().coerceAtLeast(0)
        val maxVerticalSteps = floor(maxTop / stepPx + 1e-4f).toInt().coerceAtLeast(0)
        val maxCenterXSteps = floor(maxLeft / (2f * stepPx) + 1e-4f).toInt().coerceAtLeast(0)

        val leftGrid: Float
        val rightGrid: Float
        if (anchorCenterX) {
            val centerSteps = xSteps.coerceIn(-maxCenterXSteps, maxCenterXSteps)
            val centerX = canvasWidthPx / 2f + centerSteps * stepPx
            leftGrid = centerX - widthSteps * stepPx / 2f
            rightGrid = centerX + widthSteps * stepPx / 2f
        } else if (anchorRight) {
            val safeX = xSteps.coerceIn(0, maxXSteps)
            val rightEdge = canvasWidthPx - safeX * stepPx
            rightGrid = rightEdge
            leftGrid = rightEdge - widthSteps * stepPx
        } else {
            val safeX = xSteps.coerceIn(0, maxXSteps)
            val leftEdge = safeX * stepPx
            leftGrid = leftEdge
            rightGrid = leftEdge + widthSteps * stepPx
        }

        // One vertical grid runs from the bottom edge across the whole screen. A control on
        // the top grid row shrinks or grows to reach the top edge, even when the screen
        // height leaves a remainder smaller than one grid step. There is no center grid.
        val safeBottom = bottomSteps.coerceIn(0, maxVerticalSteps)
        val bottomEdge = canvasHeightPx - safeBottom * stepPx
        val dockedToTop = safeBottom >= maxVerticalSteps
        val topGrid = if (dockedToTop) 0f else bottomEdge - heightSteps * stepPx
        val bottomGrid = bottomEdge

        val left = leftGrid.roundToInt().coerceIn(0, maxLeft.roundToInt())
        val right = rightGrid.roundToInt().coerceIn(left, canvasWidthPx.roundToInt())
        val top = topGrid.roundToInt().coerceIn(0, maxTop.roundToInt())
        val bottom = bottomGrid.roundToInt().coerceIn(top, canvasHeightPx.roundToInt())
        return ControlPixelBounds(
            left = left,
            top = top,
            width = (right - left).coerceAtLeast(1),
            height = (bottom - top).coerceAtLeast(1)
        )
    }
}

@JsonClass(generateAdapter = true)
data class ControllerPreset(
    val id: String,
    val name: String,
    val description: String,
    val category: PresetCategory,
    val isBuiltIn: Boolean,
    val opacity: Float = 0.78f,
    val theme: ControllerTheme = ControllerTheme.XBOX,
    val leftTouchSplit: Float = GridSnapper.DEFAULT_TOUCH_SPLIT,
    val leftMoveZoneEnabled: Boolean = false,
    val fpsRightZoneEnabled: Boolean = false,
    val fpsLookSensitivity: Float = TouchMouseLookFilter.DEFAULT_SENSITIVITY,
    val triggerDragAimEnabled: Boolean = true,
    val invertRightY: Boolean = false,
    val sprintButton: ControlType? = null,
    val controls: List<ControlPlacement>
) {
    fun placementFor(type: ControlType): ControlPlacement {
        return controls.firstOrNull { it.type == type }
            ?: ControlPlacement(type = type, visible = false)
    }

    /** True when this control is drawn. An enabled drag zone replaces its drawn stick control. */
    fun isControlRendered(placement: ControlPlacement): Boolean {
        val forcedVisible = !placement.type.canHide
        val replacedByZone = when (placement.type) {
            ControlType.LEFT_STICK -> leftMoveZoneEnabled
            ControlType.RIGHT_STICK -> fpsRightZoneEnabled
            else -> false
        }
        return (placement.visible || forcedVisible) && !replacedByZone
    }

    fun updatePlacement(updated: ControlPlacement): ControllerPreset {
        val exists = controls.any { it.type == updated.type }
        val next = if (exists) {
            controls.map { if (it.type == updated.type) updated else it }
        } else {
            controls + updated
        }
        return copy(controls = next)
    }

    /** Adds the overlay menu button when missing and keeps it visible. */
    fun withOverlayMenuControl(): ControllerPreset {
        val existing = controls.firstOrNull { it.type == ControlType.SETTINGS }
        val placement = (existing ?: GridSnapper.defaultSettingsPlacement()).copy(visible = true)
        if (existing == placement) return this
        return updatePlacement(placement)
    }
}

data class AppPresetBinding(
    val packageName: String,
    val appLabel: String,
    val presetId: String,
    val activityClassName: String? = null
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String
)

object GridSnapper {
    /** Physical size of one grid square and one control size step. */
    const val GRID_STEP_DP = 8f
    const val DEFAULT_CONTROL_SIZE_DP = 48f
    const val MIN_CONTROL_SIZE_DP = 40f
    const val MAX_CONTROL_SIZE_DP = 200f
    const val CONTROL_SIZE_STEPS = 6
    const val PILL_WIDTH_FACTOR = 1.45f

    /** Stored scale stays relative to the original 100dp reference so old profiles keep their size. */
    const val SCALE_REFERENCE_DP = 100f
    const val DEFAULT_SCALE = DEFAULT_CONTROL_SIZE_DP / SCALE_REFERENCE_DP
    const val MIN_SCALE = MIN_CONTROL_SIZE_DP / SCALE_REFERENCE_DP
    const val MAX_SCALE = MAX_CONTROL_SIZE_DP / SCALE_REFERENCE_DP
    const val SCALE_STEP = GRID_STEP_DP / SCALE_REFERENCE_DP
    // Size values from 40dp to 200dp in 8dp steps: 21 values, 19 interior slider steps.
    const val SCALE_SLIDER_STEPS = 19

    const val MIN_OPACITY = 0.15f
    const val MAX_OPACITY = 1.0f
    const val OPACITY_STEP = 0.05f
    const val OPACITY_STEPS = 16

    enum class HorizontalAnchor { LEFT, CENTER, RIGHT }

    /**
     * Picks the horizontal anchor from the horizontal third occupied by the control center:
     * left third -> left edge, middle third -> screen center, right third -> right edge.
     */
    fun horizontalAnchorForCenterX(centerX: Float, canvasWidthPx: Float): HorizontalAnchor {
        if (canvasWidthPx <= 0f) return HorizontalAnchor.LEFT
        val third = canvasWidthPx / 3f
        return when {
            centerX < third -> HorizontalAnchor.LEFT
            centerX < third * 2f -> HorizontalAnchor.CENTER
            else -> HorizontalAnchor.RIGHT
        }
    }

    const val DEFAULT_TOUCH_SPLIT = 0.50f
    const val MIN_TOUCH_SPLIT = 0.10f
    const val MAX_TOUCH_SPLIT = 0.90f
    const val TOUCH_SPLIT_STEP = 0.05f
    const val TOUCH_SPLIT_STEPS = 15

    fun controlSizeSteps(rawScale: Float): Int {
        val steps = (rawScale / SCALE_STEP).roundToInt()
        val minSteps = (MIN_SCALE / SCALE_STEP).roundToInt()
        val maxSteps = (MAX_SCALE / SCALE_STEP).roundToInt()
        return steps.coerceIn(minSteps, maxSteps)
    }

    fun controlSizeDp(rawScale: Float): Float = controlSizeSteps(rawScale) * GRID_STEP_DP

    fun pillWidthSteps(heightSteps: Int): Int =
        (heightSteps * PILL_WIDTH_FACTOR).roundToInt().coerceAtLeast(heightSteps)

    fun snapScale(rawScale: Float): Float = controlSizeSteps(rawScale) * SCALE_STEP

    fun snapDpToGrid(dp: Float): Float = (dp / GRID_STEP_DP).roundToInt() * GRID_STEP_DP

    fun snapOpacity(rawOpacity: Float): Float {
        val stepped = (rawOpacity / OPACITY_STEP).roundToInt() * OPACITY_STEP
        return stepped.coerceIn(MIN_OPACITY, MAX_OPACITY)
    }

    fun snapTouchSplit(rawSplit: Float): Float {
        val stepped = (rawSplit / TOUCH_SPLIT_STEP).roundToInt() * TOUCH_SPLIT_STEP
        return stepped.coerceIn(MIN_TOUCH_SPLIT, MAX_TOUCH_SPLIT)
    }

    /** Snaps the control scale and keeps step offsets valid for the current grid. */
    fun normalizePlacement(placement: ControlPlacement): ControlPlacement {
        val sized = placement.copy(scale = snapScale(placement.scale))
        val centerX = sized.anchorCenterX
        val doubleTapButton = sized.doubleTapButton?.takeIf {
            isValidStickDoubleTapBinding(sized.type, it)
        }
        return sized.copy(
            anchorRight = if (centerX) false else sized.anchorRight,
            xSteps = if (centerX) sized.xSteps else sized.xSteps.coerceAtLeast(0),
            bottomSteps = sized.bottomSteps.coerceAtLeast(0),
            doubleTapButton = doubleTapButton,
            doubleTapMode = if (doubleTapButton != null) sized.doubleTapMode else StickDoubleTapMode.PRESS_ONCE
        )
    }

    /** Bottom-right Overlay Settings button that opens the overlay menu. */
    fun defaultSettingsPlacement(): ControlPlacement = ControlPlacement(
        type = ControlType.SETTINGS,
        anchorRight = true,
        xSteps = 1,
        bottomSteps = 1,
        visible = true
    )

    /** Blank runtime template used before the user creates or imports a profile. */
    fun emptyPreset(): ControllerPreset = ControllerPreset(
        id = "preset_untitled",
        name = "Untitled",
        description = "",
        category = PresetCategory.CUSTOM,
        isBuiltIn = false,
        controls = listOf(defaultSettingsPlacement())
    )
}
