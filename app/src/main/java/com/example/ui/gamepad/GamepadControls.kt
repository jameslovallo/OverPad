package com.example.ui.gamepad

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ButtonShape
import com.example.model.ControlEdgeFlush
import com.example.model.ControlIcon
import com.example.model.ControlPlacement
import com.example.model.ControlType
import com.example.model.ControllerPreset
import com.example.model.ControllerTheme
import com.example.model.controlIconPair
import com.example.model.PresetCategory
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GamepadButtonFontFamily
import com.example.ui.theme.SlateSurfaceElevated
import com.example.ui.theme.TacticalEmerald
import com.example.ui.theme.TextPrimary
import com.example.xinput.DPadDirectionState
import com.example.xinput.TouchMouseLookFilter
import com.example.xinput.XInputControllerEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

fun ButtonShape.toComposeShape(): Shape = when (this) {
    ButtonShape.CIRCLE -> CircleShape
    ButtonShape.ROUNDED -> RoundedCornerShape(percent = 24)
    ButtonShape.PILL -> RoundedCornerShape(50)
    ButtonShape.SQUARE -> RoundedCornerShape(percent = 6)
}

/** Shared fill for every gamepad control so all elements read as one family. */
internal val ControlBackgroundColor: Color = SlateSurfaceElevated.copy(alpha = 0.92f)

/** Neutral border used when controls are grouped together. */
internal val GroupedControlBorderColor: Color = Color(0xFF475569)

internal fun controlBorderColor(default: Color, flush: ControlEdgeFlush): Color =
    if (flush.grouped) GroupedControlBorderColor else default

internal const val MAX_BUTTON_ICON_HEIGHT_FRACTION = 0.48f

private const val DOUBLE_TAP_MAX_TAP_MS = 350L
private const val DOUBLE_TAP_MAX_SPAN_MS = 600L
private const val ZONE_TAP_SLOP_DP = 24f
private const val ZONE_DOUBLE_TAP_SLOP_DP = 64f

/**
 * Detects a double tap on a single pointer stream.
 * A tap is a short touch that stays inside the tap slop.
 * A second touch-down near the first touch start, inside the double-tap time span,
 * triggers the double tap when the first touch was not a drag.
 */
internal class ZoneDoubleTapTracker(
    private val tapSlopPx: Float,
    private val doubleTapSlopPx: Float
) {
    private var activePointerId: PointerId? = null
    private var downPosition = Offset.Zero
    private var downTimeMs = 0L
    private var lastTouchDownMs = 0L
    private var lastTouchDownPosition = Offset.Zero
    private var lastTouchWasDrag = false
    private var doubleTapPointerId: PointerId? = null

    fun onDown(pointerId: PointerId, position: Offset, timeMs: Long): Boolean {
        val isDoubleTap = lastTouchDownMs > 0L &&
            !lastTouchWasDrag &&
            timeMs - lastTouchDownMs <= DOUBLE_TAP_MAX_SPAN_MS &&
            hypot(
                position.x - lastTouchDownPosition.x,
                position.y - lastTouchDownPosition.y
            ) <= doubleTapSlopPx

        activePointerId = pointerId
        downPosition = position
        downTimeMs = timeMs
        lastTouchDownMs = timeMs
        lastTouchDownPosition = position
        lastTouchWasDrag = false
        if (isDoubleTap) {
            doubleTapPointerId = pointerId
            return true
        }
        return false
    }

    fun onMove(pointerId: PointerId, position: Offset) {
        if (pointerId != activePointerId) return
        if (hypot(position.x - downPosition.x, position.y - downPosition.y) > tapSlopPx) {
            lastTouchWasDrag = true
        }
    }

    /** Returns true when the lifted pointer was the double-tap pointer. */
    fun onUp(pointerId: PointerId, position: Offset, timeMs: Long): Boolean {
        if (pointerId != activePointerId) return false
        activePointerId = null
        if (doubleTapPointerId == pointerId) {
            doubleTapPointerId = null
            lastTouchDownMs = 0L
            lastTouchWasDrag = false
            return true
        }
        val durationMs = timeMs - downTimeMs
        val distance = hypot(position.x - downPosition.x, position.y - downPosition.y)
        if (durationMs > DOUBLE_TAP_MAX_TAP_MS || distance > tapSlopPx) {
            lastTouchWasDrag = true
        }
        return false
    }

    /** Clears all state. Returns true when a double tap was still in progress. */
    fun reset(): Boolean {
        val wasDoubleTap = doubleTapPointerId != null
        activePointerId = null
        doubleTapPointerId = null
        lastTouchDownMs = 0L
        lastTouchWasDrag = false
        return wasDoubleTap
    }
}

internal fun buttonIconSizeDp(
    buttonWidthDp: Float,
    buttonHeightDp: Float
): Float = minOf(buttonWidthDp, buttonHeightDp).coerceAtLeast(0f) * MAX_BUTTON_ICON_HEIGHT_FRACTION

@Composable
fun GamepadControlNode(
    placement: ControlPlacement,
    preset: ControllerPreset,
    engine: XInputControllerEngine?,
    interactive: Boolean,
    isSelectedInEditor: Boolean = false,
    isGroupedInEditor: Boolean = false,
    hapticsEnabled: Boolean = true,
    antiDeadzone: Float = TouchMouseLookFilter.DEFAULT_ANTI_DEADZONE,
    renderScale: Float = 1f,
    flushEdges: ControlEdgeFlush = ControlEdgeFlush.NONE,
    onSettingsClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val type = placement.type
    val theme = preset.theme
    val adsTargetNeedsDrag = placement.adsButton.let { target ->
        target == ControlType.LEFT_STICK ||
            target == ControlType.RIGHT_STICK ||
            target == ControlType.DPAD
    }
    val widthDp = (placement.effectiveWidthDp() * renderScale).dp
    val heightDp = (placement.effectiveHeightDp() * renderScale).dp
    val resolvedShape = placement.resolvedShape()
    val isToggleable = placement.toggleable && type.supportsToggle
    val view = LocalView.current

    val keyCode = type.keyCode
    val engineActive: Boolean? = if (engine != null && interactive && isToggleable && keyCode != null) {
        remember(engine, keyCode) {
            engine.state.map { it.isPressed(keyCode) }.distinctUntilChanged()
        }.collectAsState(initial = engine.state.value.isPressed(keyCode)).value
    } else {
        null
    }

    fun performHaptic() {
        if (hapticsEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    val selectionShape: Shape = if (type.supportsShape) {
        DockedControlShape(resolvedShape, flushEdges)
    } else {
        RoundedCornerShape(14.dp)
    }
    val selectionModifier = if (isSelectedInEditor) {
        val selectionColor = if (isGroupedInEditor) GroupedControlBorderColor else ElectricCyan
        Modifier.border(2.dp, selectionColor, selectionShape)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(width = widthDp, height = heightDp)
            .alpha(if (placement.visible) preset.opacity else 0.25f)
            .then(selectionModifier)
            .semantics { contentDescription = type.displayName },
        contentAlignment = Alignment.Center
    ) {
        when (type) {
            ControlType.LEFT_STICK, ControlType.RIGHT_STICK -> {
                val isFpsRightMouse = type == ControlType.RIGHT_STICK &&
                    (preset.category == PresetCategory.FPS || preset.fpsRightZoneEnabled)
                ThumbstickWidget(
                    isLeft = type == ControlType.LEFT_STICK,
                    interactive = interactive,
                    invertY = (type == ControlType.RIGHT_STICK && preset.invertRightY),
                    accent = theme.stickAccent(
                        isLeft = type == ControlType.LEFT_STICK,
                        mouseLookMode = isFpsRightMouse
                    ),
                    mouseLookMode = isFpsRightMouse,
                    sensitivity = preset.fpsLookSensitivity,
                    antiDeadzone = antiDeadzone,
                    icons = controlIconPair(placement.icon, placement.icon2, placement.icon3, placement.icon4),
                    onDeflect = { x, y ->
                        if (type == ControlType.LEFT_STICK) {
                            engine?.updateLeftStick(x, y)
                        } else {
                            engine?.updateRightStickDirect(x, y)
                        }
                    },
                    grouped = flushEdges.grouped,
                    onTouchDown = { performHaptic() }
                )
            }

            ControlType.DPAD -> {
                DPadWidget(
                    baseShape = resolvedShape,
                    flushEdges = flushEdges,
                    accent = theme.buttonAccent(ControlType.DPAD),
                    interactive = interactive,
                    upIcons = controlIconPair(placement.dpadUpIcon, placement.dpadUpIcon2),
                    downIcons = controlIconPair(placement.dpadDownIcon, placement.dpadDownIcon2),
                    leftIcons = controlIconPair(placement.dpadLeftIcon, placement.dpadLeftIcon2),
                    rightIcons = controlIconPair(placement.dpadRightIcon, placement.dpadRightIcon2),
                    onDirectionChanged = { dir -> engine?.updateDPad(dir) },
                    onTouchDown = { performHaptic() }
                )
            }

            ControlType.TRIGGER_LT, ControlType.TRIGGER_RT -> {
                TriggerDragAimWidget(
                    controlType = type,
                    baseShape = resolvedShape,
                    flushEdges = flushEdges,
                    theme = theme,
                    toggleable = isToggleable,
                    engineActive = engineActive,
                    preset = preset,
                    interactive = interactive,
                    horizontalIcons = resolvedShape == ButtonShape.PILL,
                    dragTrackingEnabled = preset.triggerDragAimEnabled || adsTargetNeedsDrag,
                    antiDeadzone = antiDeadzone,
                    icons = controlIconPair(placement.icon, placement.icon2, placement.icon3, placement.icon4),
                    onUpdate = { pressed, dragX, dragY ->
                        engine?.updateTriggerWithDragAim(type, pressed, dragX, dragY)
                    },
                    onTouchDown = { performHaptic() }
                )
            }

            ControlType.BUTTON_A, ControlType.BUTTON_B, ControlType.BUTTON_X, ControlType.BUTTON_Y -> {
                FaceButtonWidget(
                    controlType = type,
                    baseShape = resolvedShape,
                    flushEdges = flushEdges,
                    theme = theme,
                    toggleable = isToggleable,
                    engineActive = engineActive,
                    interactive = interactive,
                    horizontalIcons = resolvedShape == ButtonShape.PILL,
                    icons = controlIconPair(placement.icon, placement.icon2, placement.icon3, placement.icon4),
                    onUpdate = { pressed, dragX, dragY ->
                        engine?.updateControlWithDrag(type, pressed, dragX, dragY)
                    },
                    onTouchDown = { performHaptic() }
                )
            }

            ControlType.SETTINGS -> {
                SettingsOverlayButton(
                    baseShape = resolvedShape,
                    flushEdges = flushEdges,
                    interactive = interactive,
                    horizontalIcons = resolvedShape == ButtonShape.PILL,
                    icons = controlIconPair(placement.icon, placement.icon2, placement.icon3, placement.icon4),
                    onClick = {
                        performHaptic()
                        onSettingsClick?.invoke()
                    }
                )
            }

            else -> {
                CapsuleGamepadButton(
                    controlType = type,
                    baseShape = resolvedShape,
                    flushEdges = flushEdges,
                    theme = theme,
                    toggleable = isToggleable,
                    engineActive = engineActive,
                    interactive = interactive,
                    horizontalIcons = resolvedShape == ButtonShape.PILL,
                    icons = controlIconPair(placement.icon, placement.icon2, placement.icon3, placement.icon4),
                    onUpdate = { pressed, dragX, dragY ->
                        engine?.updateControlWithDrag(type, pressed, dragX, dragY)
                    },
                    onTouchDown = { performHaptic() }
                )
            }
        }
    }
}

@Composable
private fun ThumbstickWidget(
    isLeft: Boolean,
    interactive: Boolean,
    invertY: Boolean,
    accent: Color,
    mouseLookMode: Boolean = false,
    sensitivity: Float = TouchMouseLookFilter.DEFAULT_SENSITIVITY,
    antiDeadzone: Float = TouchMouseLookFilter.DEFAULT_ANTI_DEADZONE,
    icons: List<ControlIcon> = emptyList(),
    grouped: Boolean = false,
    onDeflect: (Float, Float) -> Unit,
    onTouchDown: () -> Unit
) {
    var normX by remember { mutableFloatStateOf(0f) }
    var normY by remember { mutableFloatStateOf(0f) }
    var active by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val mouseFilter = remember { TouchMouseLookFilter() }
    val currentInvertY by rememberUpdatedState(invertY)
    val currentSensitivity by rememberUpdatedState(sensitivity)
    val currentAntiDeadzone by rememberUpdatedState(antiDeadzone)
    val currentOnDeflect by rememberUpdatedState(onDeflect)

    DisposableEffect(Unit) {
        onDispose {
            mouseFilter.reset()
        }
    }

    val touchMod = if (interactive) {
        Modifier.pointerInput(isLeft, mouseLookMode) {
            awaitPointerEventScope {
                var activePointerId: PointerId? = null
                var prevPos = Offset.Zero
                var prevTimeMs = 0L
                var vsyncJob: Job? = null

                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    if (activePointerId == null) {
                        val down = event.changes.firstOrNull { it.pressed }
                        if (down != null) {
                            activePointerId = down.id
                            active = true
                            onTouchDown()
                            if (mouseLookMode) {
                                prevPos = down.position
                                prevTimeMs = down.uptimeMillis
                                mouseFilter.onPointerDown(down.uptimeMillis)
                                normX = 0f
                                normY = 0f
                                currentOnDeflect(0f, 0f)
                                vsyncJob?.cancel()
                                vsyncJob = scope.launch {
                                    var lastFrameNanos = 0L
                                    while (isActive && activePointerId != null) {
                                        withFrameNanos { frameNanos ->
                                            val dtMs = if (lastFrameNanos == 0L) {
                                                16.67f
                                            } else {
                                                ((frameNanos - lastFrameNanos) / 1_000_000f).coerceIn(1f, 50f)
                                            }
                                            lastFrameNanos = frameNanos
                                            val output = mouseFilter.stepFrame(
                                                dtMs = dtMs,
                                                sensitivity = currentSensitivity,
                                                antiDeadzone = currentAntiDeadzone
                                            )
                                            if (output != null) {
                                                normX = output.first
                                                normY = output.second
                                                currentOnDeflect(
                                                    output.first,
                                                    if (currentInvertY) -output.second else output.second
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                val center = Offset(size.width / 2f, size.height / 2f)
                                val maxRadius = (minOf(size.width, size.height) * 0.36f).coerceAtLeast(1f)
                                val delta = down.position - center
                                val dist = hypot(delta.x, delta.y)
                                val clamped = if (dist > maxRadius) delta * (maxRadius / dist) else delta
                                normX = (clamped.x / maxRadius).coerceIn(-1f, 1f)
                                normY = (clamped.y / maxRadius).coerceIn(-1f, 1f)
                                currentOnDeflect(normX, if (currentInvertY) -normY else normY)
                            }
                            down.consume()
                        }
                    } else {
                        val change = event.changes.firstOrNull { it.id == activePointerId }
                        if (change == null || !change.pressed) {
                            activePointerId = null
                            vsyncJob?.cancel()
                            vsyncJob = null
                            mouseFilter.reset()
                            active = false
                            normX = 0f
                            normY = 0f
                            currentOnDeflect(0f, 0f)
                            change?.consume()
                        } else {
                            if (mouseLookMode) {
                                val deltaPx = change.position - prevPos
                                prevPos = change.position
                                val eventDtMs = (change.uptimeMillis - prevTimeMs).coerceIn(1L, 50L).toFloat()
                                prevTimeMs = change.uptimeMillis
                                mouseFilter.accumulateDelta(
                                    dxDp = deltaPx.x / density.density,
                                    dyDp = deltaPx.y / density.density,
                                    sensitivity = currentSensitivity,
                                    eventDtMs = eventDtMs
                                )
                            } else {
                                val center = Offset(size.width / 2f, size.height / 2f)
                                val maxRadius = (minOf(size.width, size.height) * 0.36f).coerceAtLeast(1f)
                                val delta = change.position - center
                                val dist = hypot(delta.x, delta.y)
                                val clamped = if (dist > maxRadius) delta * (maxRadius / dist) else delta
                                normX = (clamped.x / maxRadius).coerceIn(-1f, 1f)
                                normY = (clamped.y / maxRadius).coerceIn(-1f, 1f)
                                currentOnDeflect(normX, if (currentInvertY) -normY else normY)
                            }
                            change.consume()
                        }
                    }
                }
            }
        }
    } else Modifier

    BoxWithConstraints(modifier = Modifier.fillMaxSize().then(touchMod), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = size.minDimension
            val outerRadius = minDim * 0.46f
            val travelRadius = minDim * 0.28f
            val capRadius = minDim * 0.23f
            val center = Offset(size.width / 2f, size.height / 2f)

            // Recessed thumbstick gate
            drawCircle(
                color = ControlBackgroundColor,
                radius = outerRadius,
                center = center
            )
            drawCircle(
                color = if (grouped) GroupedControlBorderColor else if (active) accent else Color(0xFF3E4F6E),
                radius = outerRadius,
                center = center,
                style = Stroke(width = ControlBorderWidth.toPx())
            )

            // Subtle 8-way cardinal ticks inside gate (or crosshair ticks in mouse-look mode)
            for (i in 0 until 8) {
                val angle = (i * Math.PI / 4.0).toFloat()
                val inner = outerRadius * 0.80f
                val outer = outerRadius * 0.94f
                drawLine(
                    color = if (mouseLookMode) accent.copy(alpha = 0.45f) else Color(0xFF475569).copy(alpha = 0.65f),
                    start = center + Offset(cos(angle) * inner, sin(angle) * inner),
                    end = center + Offset(cos(angle) * outer, sin(angle) * outer),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Cap position
            val capCenter = center + Offset(normX * travelRadius, normY * travelRadius)

            // Active stick stalk / vector glow
            if (active && hypot(normX, normY) > 0.05f) {
                drawLine(
                    color = accent.copy(alpha = 0.7f),
                    start = center,
                    end = capCenter,
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Physical thumbstick cap with concave grip rings
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF334155), Color(0xFF151E2E)),
                    center = capCenter,
                    radius = capRadius
                ),
                radius = capRadius,
                center = capCenter
            )
            drawCircle(
                color = if (active) accent else Color(0xFF64748B),
                radius = capRadius,
                center = capCenter,
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = Color(0xFF0F172A).copy(alpha = 0.7f),
                radius = capRadius * 0.66f,
                center = capCenter,
                style = Stroke(width = 1.5.dp.toPx())
            )
            drawCircle(
                color = accent.copy(alpha = if (active) 0.9f else 0.35f),
                radius = capRadius * 0.24f,
                center = capCenter
            )
        }
        if (icons.isNotEmpty()) {
            val minDimDp = minOf(maxWidth, maxHeight)
            ControlIconStackGlyph(
                icons = icons,
                tint = if (active) Color.White else TextPrimary,
                widthDp = minDimDp.value * 0.60f,
                heightDp = minDimDp.value * 0.60f,
                horizontal = false,
                modifier = Modifier.offset(
                    x = minDimDp * 0.28f * normX,
                    y = minDimDp * 0.28f * normY
                )
            )
        }
    }
}

@Composable
private fun DPadWidget(
    baseShape: ButtonShape,
    flushEdges: ControlEdgeFlush,
    accent: Color,
    interactive: Boolean,
    upIcons: List<ControlIcon> = emptyList(),
    downIcons: List<ControlIcon> = emptyList(),
    leftIcons: List<ControlIcon> = emptyList(),
    rightIcons: List<ControlIcon> = emptyList(),
    onDirectionChanged: (DPadDirectionState) -> Unit,
    onTouchDown: () -> Unit
) {
    var dpadState by remember { mutableStateOf(DPadDirectionState()) }
    var touching by remember { mutableStateOf(false) }
    var flickOffset by remember { mutableStateOf(Offset.Zero) }

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val flickController = remember { DPadFlickController() }
    val currentOnDirectionChanged by rememberUpdatedState(onDirectionChanged)
    val currentOnTouchDown by rememberUpdatedState(onTouchDown)

    DisposableEffect(Unit) {
        onDispose {
            dpadState = DPadDirectionState()
            currentOnDirectionChanged(DPadDirectionState())
        }
    }

    val touchMod = if (interactive) {
        Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                var activePointerId: PointerId? = null
                var holdJob: Job? = null
                var clearPulseJob: Job? = null

                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    if (activePointerId == null) {
                        val down = event.changes.firstOrNull { it.pressed }
                        if (down != null) {
                            clearPulseJob?.cancel()
                            clearPulseJob = null
                            activePointerId = down.id
                            touching = true
                            flickOffset = Offset.Zero
                            flickController.onDown(down.position.x, down.position.y)
                            if (dpadState != DPadDirectionState()) {
                                val cleared = DPadDirectionState()
                                dpadState = cleared
                                currentOnDirectionChanged(cleared)
                            }
                            val pointerId = down.id
                            val boxWidth = size.width
                            val boxHeight = size.height
                            holdJob?.cancel()
                            holdJob = scope.launch {
                                delay(DPadFlickController.HOLD_DWELL_MS)
                                if (activePointerId == pointerId) {
                                    val holdDir = flickController.onHoldDwellElapsed(
                                        width = boxWidth,
                                        height = boxHeight,
                                        uptimeMs = SystemClock.uptimeMillis()
                                    )
                                    if (holdDir != null) {
                                        dpadState = holdDir
                                        currentOnDirectionChanged(holdDir)
                                        currentOnTouchDown()
                                    }
                                }
                            }
                            down.consume()
                        }
                    } else {
                        val change = event.changes.firstOrNull { it.id == activePointerId }
                        if (change == null || !change.pressed) {
                            activePointerId = null
                            holdJob?.cancel()
                            holdJob = null
                            touching = false
                            flickOffset = Offset.Zero

                            val outcome = flickController.onUp(
                                width = size.width,
                                height = size.height,
                                uptimeMs = change?.uptimeMillis ?: SystemClock.uptimeMillis()
                            )
                            when {
                                outcome.tapPulseDirection != null -> {
                                    val pulse = outcome.tapPulseDirection
                                    dpadState = pulse
                                    currentOnDirectionChanged(pulse)
                                    currentOnTouchDown()
                                    clearPulseJob?.cancel()
                                    clearPulseJob = scope.launch {
                                        delay(DPadFlickController.MIN_FLICK_PULSE_MS)
                                        val cleared = DPadDirectionState()
                                        dpadState = cleared
                                        currentOnDirectionChanged(cleared)
                                    }
                                }
                                outcome.shouldDeferClearMs > 0L -> {
                                    clearPulseJob?.cancel()
                                    clearPulseJob = scope.launch {
                                        delay(outcome.shouldDeferClearMs)
                                        val cleared = DPadDirectionState()
                                        dpadState = cleared
                                        currentOnDirectionChanged(cleared)
                                    }
                                }
                                else -> {
                                    val cleared = DPadDirectionState()
                                    dpadState = cleared
                                    currentOnDirectionChanged(cleared)
                                }
                            }
                            change?.consume()
                        } else {
                            val move = flickController.onMove(
                                x = change.position.x,
                                y = change.position.y,
                                densityPx = density.density,
                                uptimeMs = change.uptimeMillis
                            )
                            if (move.isFlickActive) {
                                holdJob?.cancel()
                                holdJob = null
                                flickOffset = Offset(move.visualOffsetXFraction, move.visualOffsetYFraction)
                            }
                            if (move.directionChanged) {
                                dpadState = move.direction
                                currentOnDirectionChanged(move.direction)
                                if (move.direction != DPadDirectionState()) {
                                    currentOnTouchDown()
                                }
                            }
                            change.consume()
                        }
                    }
                }
            }
        }
    } else Modifier

    val isLit = touching || dpadState != DPadDirectionState()
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .controlSurface(
                backgroundColor = ControlBackgroundColor,
                borderWidth = ControlBorderWidth,
                borderColor = controlBorderColor(
                    default = if (isLit) accent.copy(alpha = 0.78f) else Color(0xFF3A4A66),
                    flush = flushEdges
                ),
                baseShape = baseShape,
                flush = flushEdges
            )
            .then(touchMod),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f
            val minDim = size.minDimension
            val stemStartX = minDim * 0.11f
            val stemStartY = minDim * 0.11f
            val tipDistX = w * 0.36f
            val tipDistY = h * 0.36f
            val headBack = minDim * 0.085f
            val headWing = minDim * 0.082f
            val strokeWidth = (minDim * 0.022f).coerceAtLeast(1.8.dp.toPx())
            val haloRadius = minDim * 0.13f

            fun drawStemmedArrow(
                stemStart: Offset,
                tip: Offset,
                wing1: Offset,
                wing2: Offset,
                lit: Boolean
            ) {
                val arrowColor = if (lit) accent else Color(0xFFCBD5E1)
                if (lit) {
                    val haloCenter = Offset(
                        stemStart.x + (tip.x - stemStart.x) * 0.80f,
                        stemStart.y + (tip.y - stemStart.y) * 0.80f
                    )
                    drawCircle(
                        color = accent.copy(alpha = 0.24f),
                        radius = haloRadius,
                        center = haloCenter
                    )
                }

                // Thin stem with rounded caps, fading smoothly to transparent toward the center
                drawLine(
                    brush = Brush.linearGradient(
                        0.0f to arrowColor.copy(alpha = 0f),
                        0.78f to arrowColor,
                        1.0f to arrowColor,
                        start = stemStart,
                        end = tip
                    ),
                    start = stemStart,
                    end = tip,
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )

                // Thin arrowhead chevron with rounded caps and rounded tip join
                val headPath = Path().apply {
                    moveTo(wing1.x, wing1.y)
                    lineTo(tip.x, tip.y)
                    lineTo(wing2.x, wing2.y)
                }
                drawPath(
                    path = headPath,
                    color = arrowColor,
                    style = Stroke(
                        width = strokeWidth,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // Up arrow (hidden when a custom icon replaces it)
            if (upIcons.isEmpty()) {
                val upTip = Offset(cx, cy - tipDistY)
                drawStemmedArrow(
                    stemStart = Offset(cx, cy - stemStartY),
                    tip = upTip,
                    wing1 = Offset(upTip.x - headWing, upTip.y + headBack),
                    wing2 = Offset(upTip.x + headWing, upTip.y + headBack),
                    lit = dpadState.up
                )
            }

            // Down arrow (hidden when a custom icon replaces it)
            if (downIcons.isEmpty()) {
                val downTip = Offset(cx, cy + tipDistY)
                drawStemmedArrow(
                    stemStart = Offset(cx, cy + stemStartY),
                    tip = downTip,
                    wing1 = Offset(downTip.x - headWing, downTip.y - headBack),
                    wing2 = Offset(downTip.x + headWing, downTip.y - headBack),
                    lit = dpadState.down
                )
            }

            // Left arrow (hidden when a custom icon replaces it)
            if (leftIcons.isEmpty()) {
                val leftTip = Offset(cx - tipDistX, cy)
                drawStemmedArrow(
                    stemStart = Offset(cx - stemStartX, cy),
                    tip = leftTip,
                    wing1 = Offset(leftTip.x + headBack, leftTip.y - headWing),
                    wing2 = Offset(leftTip.x + headBack, leftTip.y + headWing),
                    lit = dpadState.left
                )
            }

            // Right arrow (hidden when a custom icon replaces it)
            if (rightIcons.isEmpty()) {
                val rightTip = Offset(cx + tipDistX, cy)
                drawStemmedArrow(
                    stemStart = Offset(cx + stemStartX, cy),
                    tip = rightTip,
                    wing1 = Offset(rightTip.x - headBack, rightTip.y - headWing),
                    wing2 = Offset(rightTip.x - headBack, rightTip.y + headWing),
                    lit = dpadState.right
                )
            }

            // Live flick puck feedback while touching
            if (touching) {
                val puckRadius = minDim * 0.055f
                val puckCenter = Offset(
                    cx + flickOffset.x * w * 0.24f,
                    cy + flickOffset.y * h * 0.24f
                )
                if (hypot(flickOffset.x, flickOffset.y) > 0.05f) {
                    drawLine(
                        color = accent.copy(alpha = 0.6f),
                        start = Offset(cx, cy),
                        end = puckCenter,
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                drawCircle(
                    color = accent.copy(alpha = if (dpadState != DPadDirectionState()) 0.78f else 0.40f),
                    radius = puckRadius,
                    center = puckCenter
                )
            }
        }
        val dpadIconSize = minOf(maxWidth, maxHeight) * 0.24f
        if (upIcons.isNotEmpty()) {
            ControlIconPairGlyph(
                icons = upIcons,
                tint = if (dpadState.up) accent else Color(0xFFCBD5E1),
                size = dpadIconSize,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = maxHeight * 0.26f - dpadIconSize / 2f)
            )
        }
        if (downIcons.isNotEmpty()) {
            ControlIconPairGlyph(
                icons = downIcons,
                tint = if (dpadState.down) accent else Color(0xFFCBD5E1),
                size = dpadIconSize,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = -(maxHeight * 0.26f - dpadIconSize / 2f))
            )
        }
        if (leftIcons.isNotEmpty()) {
            ControlIconPairGlyph(
                icons = leftIcons,
                tint = if (dpadState.left) accent else Color(0xFFCBD5E1),
                size = dpadIconSize,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = maxWidth * 0.26f - dpadIconSize / 2f)
            )
        }
        if (rightIcons.isNotEmpty()) {
            ControlIconPairGlyph(
                icons = rightIcons,
                tint = if (dpadState.right) accent else Color(0xFFCBD5E1),
                size = dpadIconSize,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = -(maxWidth * 0.26f - dpadIconSize / 2f))
            )
        }
    }
}

@Composable
private fun TriggerDragAimWidget(
    controlType: ControlType,
    baseShape: ButtonShape,
    flushEdges: ControlEdgeFlush,
    theme: ControllerTheme,
    toggleable: Boolean,
    engineActive: Boolean?,
    preset: ControllerPreset,
    interactive: Boolean,
    horizontalIcons: Boolean = false,
    dragTrackingEnabled: Boolean,
    antiDeadzone: Float = TouchMouseLookFilter.DEFAULT_ANTI_DEADZONE,
    icons: List<ControlIcon> = emptyList(),
    onUpdate: (pressed: Boolean, dragX: Float, dragY: Float) -> Unit,
    onTouchDown: () -> Unit
) {
    var pressed by remember(controlType, toggleable) { mutableStateOf(false) }
    var dragVecX by remember { mutableFloatStateOf(0f) }
    var dragVecY by remember { mutableFloatStateOf(0f) }
    var isHoldingPointer by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val swipeFilter = remember { TouchMouseLookFilter() }
    val activeColor = theme.buttonAccent(controlType)

    val currentSensitivity by rememberUpdatedState(preset.fpsLookSensitivity)
    val currentInvertY by rememberUpdatedState(preset.invertRightY)
    val currentAntiDeadzone by rememberUpdatedState(antiDeadzone)
    val currentOnUpdate by rememberUpdatedState(onUpdate)
    val currentToggleable by rememberUpdatedState(toggleable)

    LaunchedEffect(engineActive, toggleable) {
        if (toggleable && engineActive != null) {
            pressed = engineActive
        } else if (!toggleable && !isHoldingPointer && pressed) {
            pressed = false
            currentOnUpdate(false, 0f, 0f)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            swipeFilter.reset()
        }
    }

    val touchMod = if (interactive) {
        Modifier.pointerInput(controlType, dragTrackingEnabled, toggleable) {
            awaitPointerEventScope {
                var activePointerId: PointerId? = null
                var downPos = Offset.Zero
                var prevPos = Offset.Zero
                var prevTimeMs = 0L
                var hasStartedDrag = false
                var vsyncJob: Job? = null
                var sessionLatchedState = false

                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    if (activePointerId == null) {
                        val down = event.changes.firstOrNull { it.pressed }
                        if (down != null) {
                            activePointerId = down.id
                            isHoldingPointer = true
                            downPos = down.position
                            prevPos = down.position
                            prevTimeMs = down.uptimeMillis
                            hasStartedDrag = false
                            sessionLatchedState = if (currentToggleable) !pressed else true
                            pressed = sessionLatchedState
                            dragVecX = 0f
                            dragVecY = 0f
                            onTouchDown()
                            currentOnUpdate(sessionLatchedState, 0f, 0f)
                            down.consume()
                        }
                    } else {
                        val change = event.changes.firstOrNull { it.id == activePointerId }
                        if (change == null || !change.pressed) {
                            activePointerId = null
                            isHoldingPointer = false
                            hasStartedDrag = false
                            vsyncJob?.cancel()
                            vsyncJob = null
                            swipeFilter.reset()
                            val keepActive = if (currentToggleable) sessionLatchedState else false
                            pressed = keepActive
                            dragVecX = 0f
                            dragVecY = 0f
                            currentOnUpdate(keepActive, 0f, 0f)
                            change?.consume()
                        } else {
                            if (dragTrackingEnabled && (!currentToggleable || sessionLatchedState)) {
                                if (!hasStartedDrag) {
                                    val fromDown = change.position - downPos
                                    val fromDownDp = hypot(fromDown.x, fromDown.y) / density.density
                                    if (fromDownDp > TRIGGER_DRAG_SQUISH_GUARD_DP) {
                                        hasStartedDrag = true
                                        prevPos = change.position
                                        val startDtMs = (change.uptimeMillis - prevTimeMs).coerceIn(1L, 50L).toFloat()
                                        prevTimeMs = change.uptimeMillis
                                        swipeFilter.onPointerDown(change.uptimeMillis)
                                        swipeFilter.accumulateDelta(
                                            dxDp = fromDown.x / density.density,
                                            dyDp = fromDown.y / density.density,
                                            sensitivity = currentSensitivity,
                                            eventDtMs = startDtMs
                                        )

                                        vsyncJob?.cancel()
                                        vsyncJob = scope.launch {
                                            var lastFrameNanos = 0L
                                            while (isActive && activePointerId != null) {
                                                withFrameNanos { frameNanos ->
                                                    val dtMs = if (lastFrameNanos == 0L) {
                                                        16.67f
                                                    } else {
                                                        ((frameNanos - lastFrameNanos) / 1_000_000f).coerceIn(1f, 50f)
                                                    }
                                                    lastFrameNanos = frameNanos
                                                    val output = swipeFilter.stepFrame(
                                                        dtMs = dtMs,
                                                        sensitivity = currentSensitivity,
                                                        antiDeadzone = currentAntiDeadzone
                                                    )
                                                    if (output != null) {
                                                        dragVecX = output.first
                                                        dragVecY = output.second
                                                        currentOnUpdate(
                                                            true,
                                                            output.first,
                                                            if (currentInvertY) -output.second else output.second
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    val step = change.position - prevPos
                                    prevPos = change.position
                                    val eventDtMs = (change.uptimeMillis - prevTimeMs).coerceIn(1L, 50L).toFloat()
                                    prevTimeMs = change.uptimeMillis
                                    swipeFilter.accumulateDelta(
                                        dxDp = step.x / density.density,
                                        dyDp = step.y / density.density,
                                        sensitivity = currentSensitivity,
                                        eventDtMs = eventDtMs
                                    )
                                }
                            }
                            change.consume()
                        }
                    }
                }
            }
        }
    } else Modifier

    val effectivePressed = if (toggleable && engineActive != null) engineActive else pressed

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .controlSurface(
                backgroundColor = ControlBackgroundColor,
                borderWidth = ControlBorderWidth,
                borderColor = controlBorderColor(
                    default = if (effectivePressed) activeColor else Color(0xFF475569),
                    flush = flushEdges
                ),
                baseShape = baseShape,
                flush = flushEdges
            )
            .then(touchMod),
        contentAlignment = Alignment.Center
    ) {
        val minDim = minOf(maxWidth, maxHeight)
        if (effectivePressed && preset.triggerDragAimEnabled && isHoldingPointer) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                val end = c + Offset(dragVecX * (size.width * 0.36f), dragVecY * (size.height * 0.36f))
                drawLine(
                    color = ElectricCyan,
                    start = c,
                    end = end,
                    strokeWidth = 2.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(color = ElectricCyan, radius = 4.dp.toPx(), center = end)
            }
        }
        val iconTint = if (effectivePressed) Color.White else TextPrimary
        val iconSizeDp = buttonIconSizeDp(maxWidth.value, maxHeight.value).dp
        if (icons.isNotEmpty()) {
            ControlIconStackGlyph(
                icons = icons,
                tint = iconTint,
                widthDp = maxWidth.value,
                heightDp = maxHeight.value,
                horizontal = horizontalIcons
            )
        } else {
            GamepadControlGlyph(
                controlType = controlType,
                theme = theme,
                tint = iconTint,
                size = iconSizeDp
            )
        }
        if (toggleable) {
            ToggleLatchIndicator(
                latched = effectivePressed,
                activeColor = activeColor,
                dotSize = (minDim * 0.13f).coerceIn(4.dp, 7.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = (minDim * 0.08f).coerceAtLeast(2.dp))
            )
        }
    }
}

@Composable
private fun FaceButtonWidget(
    controlType: ControlType,
    baseShape: ButtonShape,
    flushEdges: ControlEdgeFlush,
    theme: ControllerTheme,
    toggleable: Boolean,
    engineActive: Boolean?,
    interactive: Boolean,
    horizontalIcons: Boolean = false,
    icons: List<ControlIcon> = emptyList(),
    onUpdate: (pressed: Boolean, dragX: Float, dragY: Float) -> Unit,
    onTouchDown: () -> Unit
) {
    var pressed by remember(controlType, toggleable) { mutableStateOf(false) }

    val accentColor = theme.buttonAccent(controlType)

    val currentToggleable by rememberUpdatedState(toggleable)
    val currentOnUpdate by rememberUpdatedState(onUpdate)
    val currentOnTouchDown by rememberUpdatedState(onTouchDown)

    LaunchedEffect(engineActive, toggleable) {
        if (toggleable && engineActive != null) {
            pressed = engineActive
        } else if (!toggleable && pressed) {
            pressed = false
            currentOnUpdate(false, 0f, 0f)
        }
    }

    val touchMod = if (interactive) {
        Modifier.pointerInput(controlType, toggleable) {
            val minDimPx = minOf(size.width, size.height).toFloat()
            awaitPointerEventScope {
                var activePointerId: PointerId? = null
                var downPos = Offset.Zero
                var lastDragX = 0f
                var lastDragY = 0f
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    if (activePointerId == null) {
                        val down = event.changes.firstOrNull { it.pressed }
                        if (down != null) {
                            activePointerId = down.id
                            downPos = down.position
                            lastDragX = 0f
                            lastDragY = 0f
                            if (currentToggleable) {
                                val next = !pressed
                                pressed = next
                                if (next) currentOnTouchDown()
                                currentOnUpdate(next, 0f, 0f)
                            } else {
                                pressed = true
                                currentOnTouchDown()
                                currentOnUpdate(true, 0f, 0f)
                            }
                            down.consume()
                        }
                    } else {
                        val change = event.changes.firstOrNull { it.id == activePointerId }
                        if (change == null || !change.pressed) {
                            activePointerId = null
                            lastDragX = 0f
                            lastDragY = 0f
                            if (!currentToggleable) {
                                pressed = false
                                currentOnUpdate(false, 0f, 0f)
                            } else if (pressed) {
                                currentOnUpdate(true, 0f, 0f)
                            }
                            change?.consume()
                        } else {
                            val drag = computeButtonDragVector(
                                dxPx = change.position.x - downPos.x,
                                dyPx = change.position.y - downPos.y,
                                minDimPx = minDimPx
                            )
                            if (drag.first != lastDragX || drag.second != lastDragY) {
                                lastDragX = drag.first
                                lastDragY = drag.second
                                currentOnUpdate(pressed, drag.first, drag.second)
                            }
                            change.consume()
                        }
                    }
                }
            }
        }
    } else Modifier

    val effectivePressed = if (toggleable && engineActive != null) engineActive else pressed

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .controlSurface(
                backgroundColor = ControlBackgroundColor,
                borderWidth = ControlBorderWidth,
                borderColor = controlBorderColor(
                    default = if (effectivePressed) accentColor else accentColor.copy(alpha = 0.78f),
                    flush = flushEdges
                ),
                baseShape = baseShape,
                flush = flushEdges
            )
            .then(touchMod),
        contentAlignment = Alignment.Center
    ) {
        val minDim = minOf(maxWidth, maxHeight)
        val labelColor = if (effectivePressed) Color.White else accentColor
        if (icons.isNotEmpty()) {
            ControlIconStackGlyph(
                icons = icons,
                tint = labelColor,
                widthDp = maxWidth.value,
                heightDp = maxHeight.value,
                horizontal = horizontalIcons
            )
        } else {
            FaceButtonGlyph(
                controlType = controlType,
                theme = theme,
                tint = labelColor,
                sizeDp = minDim.value
            )
        }
        if (toggleable) {
            ToggleLatchIndicator(
                latched = effectivePressed,
                activeColor = accentColor,
                dotSize = (minDim * 0.12f).coerceIn(4.dp, 7.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = (minDim * 0.08f).coerceAtLeast(2.dp))
            )
        }
    }
}

@Composable
private fun CapsuleGamepadButton(
    controlType: ControlType,
    baseShape: ButtonShape,
    flushEdges: ControlEdgeFlush,
    theme: ControllerTheme,
    toggleable: Boolean,
    engineActive: Boolean?,
    interactive: Boolean,
    horizontalIcons: Boolean = false,
    icons: List<ControlIcon> = emptyList(),
    onUpdate: (pressed: Boolean, dragX: Float, dragY: Float) -> Unit,
    onTouchDown: () -> Unit
) {
    var pressed by remember(controlType, toggleable) { mutableStateOf(false) }
    val accentColor = theme.buttonAccent(controlType)

    val currentToggleable by rememberUpdatedState(toggleable)
    val currentOnUpdate by rememberUpdatedState(onUpdate)
    val currentOnTouchDown by rememberUpdatedState(onTouchDown)

    LaunchedEffect(engineActive, toggleable) {
        if (toggleable && engineActive != null) {
            pressed = engineActive
        } else if (!toggleable && pressed) {
            pressed = false
            currentOnUpdate(false, 0f, 0f)
        }
    }

    val touchMod = if (interactive) {
        Modifier.pointerInput(controlType, toggleable) {
            val minDimPx = minOf(size.width, size.height).toFloat()
            awaitPointerEventScope {
                var activePointerId: PointerId? = null
                var downPos = Offset.Zero
                var lastDragX = 0f
                var lastDragY = 0f
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    if (activePointerId == null) {
                        val down = event.changes.firstOrNull { it.pressed }
                        if (down != null) {
                            activePointerId = down.id
                            downPos = down.position
                            lastDragX = 0f
                            lastDragY = 0f
                            if (currentToggleable) {
                                val next = !pressed
                                pressed = next
                                if (next) currentOnTouchDown()
                                currentOnUpdate(next, 0f, 0f)
                            } else {
                                pressed = true
                                currentOnTouchDown()
                                currentOnUpdate(true, 0f, 0f)
                            }
                            down.consume()
                        }
                    } else {
                        val change = event.changes.firstOrNull { it.id == activePointerId }
                        if (change == null || !change.pressed) {
                            activePointerId = null
                            lastDragX = 0f
                            lastDragY = 0f
                            if (!currentToggleable) {
                                pressed = false
                                currentOnUpdate(false, 0f, 0f)
                            } else if (pressed) {
                                currentOnUpdate(true, 0f, 0f)
                            }
                            change?.consume()
                        } else {
                            val drag = computeButtonDragVector(
                                dxPx = change.position.x - downPos.x,
                                dyPx = change.position.y - downPos.y,
                                minDimPx = minDimPx
                            )
                            if (drag.first != lastDragX || drag.second != lastDragY) {
                                lastDragX = drag.first
                                lastDragY = drag.second
                                currentOnUpdate(pressed, drag.first, drag.second)
                            }
                            change.consume()
                        }
                    }
                }
            }
        }
    } else Modifier

    val effectivePressed = if (toggleable && engineActive != null) engineActive else pressed
    val contentTint = if (effectivePressed) Color.White else TextPrimary

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .controlSurface(
                backgroundColor = ControlBackgroundColor,
                borderWidth = ControlBorderWidth,
                borderColor = controlBorderColor(
                    default = if (effectivePressed) accentColor else Color(0xFF475569),
                    flush = flushEdges
                ),
                baseShape = baseShape,
                flush = flushEdges
            )
            .then(touchMod),
        contentAlignment = Alignment.Center
    ) {
        val minDim = minOf(maxWidth, maxHeight)
        when {
            icons.isNotEmpty() -> ControlIconStackGlyph(
                icons = icons,
                tint = contentTint,
                widthDp = maxWidth.value,
                heightDp = maxHeight.value,
                horizontal = horizontalIcons
            )
            controlType.hasCustomIcon() -> GamepadControlGlyph(
                controlType = controlType,
                theme = theme,
                tint = contentTint,
                size = buttonIconSizeDp(maxWidth.value, maxHeight.value).dp
            )
            else -> Text(
                text = controlType.shortLabel,
                fontFamily = GamepadButtonFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = if (controlType.shortLabel.length == 1) (minDim.value * 0.34f).sp else (minDim.value * 0.28f).sp,
                color = contentTint
            )
        }
        if (toggleable) {
            ToggleLatchIndicator(
                latched = effectivePressed,
                activeColor = accentColor,
                dotSize = (minDim * 0.12f).coerceIn(4.dp, 6.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = (minDim * 0.08f).coerceAtLeast(2.dp))
            )
        }
    }
}

internal fun computeButtonDragVector(dxPx: Float, dyPx: Float, minDimPx: Float): Pair<Float, Float> {
    if (minDimPx <= 0f) return 0f to 0f
    val deadzone = minDimPx * BUTTON_DRAG_DEADZONE_FRACTION
    val fullRadius = (minDimPx * BUTTON_DRAG_FULL_RADIUS_FRACTION).coerceAtLeast(deadzone + 1f)
    val dist = hypot(dxPx, dyPx)
    if (dist <= deadzone) return 0f to 0f
    val magnitude = ((dist - deadzone) / (fullRadius - deadzone)).coerceIn(0f, 1f)
    return ((dxPx / dist) * magnitude).coerceIn(-1f, 1f) to
        ((dyPx / dist) * magnitude).coerceIn(-1f, 1f)
}

private const val BUTTON_DRAG_DEADZONE_FRACTION = 0.08f
private const val BUTTON_DRAG_FULL_RADIUS_FRACTION = 0.35f

@Composable
private fun ToggleLatchIndicator(
    latched: Boolean,
    activeColor: Color,
    dotSize: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(dotSize)
            .clip(CircleShape)
            .background(if (latched) activeColor else Color.White.copy(alpha = 0.25f))
            .border(0.75.dp, if (latched) Color.White else activeColor.copy(alpha = 0.7f), CircleShape)
    )
}

@Composable
private fun SettingsOverlayButton(
    baseShape: ButtonShape,
    flushEdges: ControlEdgeFlush,
    interactive: Boolean,
    horizontalIcons: Boolean = false,
    icons: List<ControlIcon> = emptyList(),
    onClick: () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val touchMod = if (interactive) {
        Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                var activePointerId: PointerId? = null
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    if (activePointerId == null) {
                        val down = event.changes.firstOrNull { it.pressed }
                        if (down != null) {
                            activePointerId = down.id
                            pressed = true
                            down.consume()
                        }
                    } else {
                        val change = event.changes.firstOrNull { it.id == activePointerId }
                        if (change == null || !change.pressed) {
                            activePointerId = null
                            if (pressed) {
                                pressed = false
                                onClick()
                            }
                            change?.consume()
                        } else {
                            change.consume()
                        }
                    }
                }
            }
        }
    } else Modifier

    val contentTint = if (pressed) Color.White else TextPrimary

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .controlSurface(
                backgroundColor = ControlBackgroundColor,
                borderWidth = ControlBorderWidth,
                borderColor = controlBorderColor(
                    default = if (pressed) ElectricCyan else Color(0xFF475569),
                    flush = flushEdges
                ),
                baseShape = baseShape,
                flush = flushEdges
            )
            .then(touchMod),
        contentAlignment = Alignment.Center
    ) {
        if (icons.isNotEmpty()) {
            ControlIconStackGlyph(
                icons = icons,
                tint = contentTint,
                widthDp = maxWidth.value,
                heightDp = maxHeight.value,
                horizontal = horizontalIcons
            )
        } else {
            GamepadControlIcon(
                controlType = ControlType.SETTINGS,
                tint = contentTint,
                size = buttonIconSizeDp(maxWidth.value, maxHeight.value).dp
            )
        }
    }
}

private const val TRIGGER_DRAG_SQUISH_GUARD_DP = 1.5f

internal data class LeftMoveZoneOutput(
    val active: Boolean,
    val anchorX: Float,
    val anchorY: Float,
    val thumbX: Float,
    val thumbY: Float,
    val normX: Float,
    val normY: Float
)

/**
 * Pure-Kotlin state machine for the left tap-anywhere floating thumbstick.
 * Anchors on touch-down and follows continuous single-direction drags seamlessly
 * across arbitrary distances via a soft leash, holding steady deflection while
 * stationary and resetting only when all fingers release.
 */
internal class LeftMoveZoneController {
    var anchorX: Float = 0f
        private set
    var anchorY: Float = 0f
        private set
    var isActive: Boolean = false
        private set

    fun onDown(x: Float, y: Float): LeftMoveZoneOutput {
        anchorX = x
        anchorY = y
        isActive = true
        return LeftMoveZoneOutput(
            active = true,
            anchorX = x,
            anchorY = y,
            thumbX = x,
            thumbY = y,
            normX = 0f,
            normY = 0f
        )
    }

    fun onMove(x: Float, y: Float, densityPx: Float): LeftMoveZoneOutput {
        val safeDensity = densityPx.coerceAtLeast(0.5f)
        val maxRadiusPx = (MAX_RADIUS_DP * safeDensity).coerceAtLeast(1f)
        val leashRadiusPx = maxRadiusPx * LEASH_MULTIPLIER

        if (!isActive) {
            return onDown(x, y)
        }

        var dx = x - anchorX
        var dy = y - anchorY
        val dist = hypot(dx, dy)
        if (dist > leashRadiusPx && dist > 0.0001f) {
            val leashScale = leashRadiusPx / dist
            anchorX = x - dx * leashScale
            anchorY = y - dy * leashScale
            dx = x - anchorX
            dy = y - anchorY
        }

        val clampedDist = hypot(dx, dy)
        val clampedDx: Float
        val clampedDy: Float
        if (clampedDist > maxRadiusPx && clampedDist > 0.0001f) {
            val clampScale = maxRadiusPx / clampedDist
            clampedDx = dx * clampScale
            clampedDy = dy * clampScale
        } else {
            clampedDx = dx
            clampedDy = dy
        }

        return LeftMoveZoneOutput(
            active = true,
            anchorX = anchorX,
            anchorY = anchorY,
            thumbX = anchorX + clampedDx,
            thumbY = anchorY + clampedDy,
            normX = (clampedDx / maxRadiusPx).coerceIn(-1f, 1f),
            normY = (clampedDy / maxRadiusPx).coerceIn(-1f, 1f)
        )
    }

    fun onUp(): LeftMoveZoneOutput {
        isActive = false
        return LeftMoveZoneOutput(
            active = false,
            anchorX = anchorX,
            anchorY = anchorY,
            thumbX = anchorX,
            thumbY = anchorY,
            normX = 0f,
            normY = 0f
        )
    }

    companion object {
        const val MAX_RADIUS_DP = 44f
        const val LEASH_MULTIPLIER = 1.5f
    }
}

/**
 * Left-side tap-anywhere floating thumbstick movement surface.
 * Touch-down anchors a virtual stick origin beneath the finger; dragging deflects
 * Left Thumbstick (LX, LY) smoothly with a soft leash for quick direction reversals.
 */
@Composable
fun LeftMoveZoneSurface(
    preset: ControllerPreset,
    engine: XInputControllerEngine?,
    showGuideOverlay: Boolean,
    hapticsEnabled: Boolean = true,
    onActiveTouchYChanged: ((Float?) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (!preset.leftMoveZoneEnabled) return

    val density = LocalDensity.current
    val view = LocalView.current
    val moveController = remember { LeftMoveZoneController() }
    var activeMove by remember { mutableStateOf(false) }
    var anchorPos by remember { mutableStateOf(Offset.Zero) }
    var thumbPos by remember { mutableStateOf(Offset.Zero) }

    val currentEngine by rememberUpdatedState(engine)
    val currentHaptics by rememberUpdatedState(hapticsEnabled)
    val currentTouchYCallback by rememberUpdatedState(onActiveTouchYChanged)
    val currentDoubleTapEnabled by rememberUpdatedState(
        preset.placementFor(ControlType.LEFT_STICK).doubleTapButton != null
    )

    DisposableEffect(Unit) {
        onDispose {
            view.parent?.requestDisallowInterceptTouchEvent(false)
            currentTouchYCallback?.invoke(null)
            moveController.onUp()
            currentEngine?.updateLeftMoveZoneStick(0f, 0f)
            currentEngine?.onStickDoubleTapRelease(ControlType.LEFT_STICK)
        }
    }

    Box(
        modifier = modifier
            .pointerInput(preset.leftMoveZoneEnabled) {
                val doubleTapTracker = ZoneDoubleTapTracker(
                    tapSlopPx = ZONE_TAP_SLOP_DP.dp.toPx(),
                    doubleTapSlopPx = ZONE_DOUBLE_TAP_SLOP_DP.dp.toPx()
                )
                awaitPointerEventScope {
                    var activePointerId: PointerId? = null
                    var lastEmittedX = 0f
                    var lastEmittedY = 0f

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        if (activePointerId == null) {
                            val down = event.changes.firstOrNull { it.pressed }
                            if (down != null) {
                                activePointerId = down.id
                                view.parent?.requestDisallowInterceptTouchEvent(true)
                                if (currentDoubleTapEnabled &&
                                    doubleTapTracker.onDown(down.id, down.position, down.uptimeMillis)
                                ) {
                                    currentEngine?.onStickDoubleTap(ControlType.LEFT_STICK)
                                }
                                val out = moveController.onDown(down.position.x, down.position.y)
                                anchorPos = Offset(out.anchorX, out.anchorY)
                                thumbPos = Offset(out.thumbX, out.thumbY)
                                activeMove = true
                                currentTouchYCallback?.invoke(down.position.y)
                                if (currentHaptics) {
                                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                }
                                lastEmittedX = 0f
                                lastEmittedY = 0f
                                currentEngine?.updateLeftMoveZoneStick(0f, 0f)
                                event.changes.forEach { if (it.pressed) it.consume() }
                            }
                        } else {
                            val change = event.changes.firstOrNull { it.id == activePointerId }
                            if (change == null || !change.pressed) {
                                val handoff = event.changes.firstOrNull {
                                    it.id != activePointerId && it.pressed
                                }
                                if (handoff != null) {
                                    if (doubleTapTracker.reset()) {
                                        currentEngine?.onStickDoubleTapRelease(ControlType.LEFT_STICK)
                                    }
                                    activePointerId = handoff.id
                                    val out = moveController.onDown(handoff.position.x, handoff.position.y)
                                    anchorPos = Offset(out.anchorX, out.anchorY)
                                    thumbPos = Offset(out.thumbX, out.thumbY)
                                    activeMove = true
                                    currentTouchYCallback?.invoke(handoff.position.y)
                                    lastEmittedX = 0f
                                    lastEmittedY = 0f
                                    currentEngine?.updateLeftMoveZoneStick(0f, 0f)
                                    event.changes.forEach { it.consume() }
                                } else {
                                    val liftedPointerId = activePointerId
                                    activePointerId = null
                                    val wasDoubleTap = if (liftedPointerId != null && change != null) {
                                        doubleTapTracker.onUp(
                                            pointerId = liftedPointerId,
                                            position = change.position,
                                            timeMs = change.uptimeMillis
                                        )
                                    } else {
                                        doubleTapTracker.reset()
                                        false
                                    }
                                    moveController.onUp()
                                    activeMove = false
                                    view.parent?.requestDisallowInterceptTouchEvent(false)
                                    currentTouchYCallback?.invoke(null)
                                    lastEmittedX = 0f
                                    lastEmittedY = 0f
                                    currentEngine?.updateLeftMoveZoneStick(0f, 0f)
                                    if (wasDoubleTap) {
                                        currentEngine?.onStickDoubleTapRelease(ControlType.LEFT_STICK)
                                    }
                                    change?.consume()
                                }
                            } else {
                                doubleTapTracker.onMove(change.id, change.position)
                                val out = moveController.onMove(
                                    x = change.position.x,
                                    y = change.position.y,
                                    densityPx = density.density
                                )
                                anchorPos = Offset(out.anchorX, out.anchorY)
                                thumbPos = Offset(out.thumbX, out.thumbY)
                                currentTouchYCallback?.invoke(change.position.y)
                                if (
                                    abs(out.normX - lastEmittedX) > 0.0005f ||
                                    abs(out.normY - lastEmittedY) > 0.0005f
                                ) {
                                    lastEmittedX = out.normX
                                    lastEmittedY = out.normY
                                    currentEngine?.updateLeftMoveZoneStick(out.normX, out.normY)
                                }
                                event.changes.forEach {
                                    if (it.id == activePointerId || it.pressed) it.consume()
                                }
                            }
                        }
                    }
                }
            }
    ) {
        if (showGuideOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TacticalEmerald.copy(alpha = if (activeMove) 0.09f else 0.04f))
                    .border(
                        width = 1.dp,
                        color = TacticalEmerald.copy(alpha = if (activeMove) 0.45f else 0.22f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(10.dp),
                contentAlignment = Alignment.TopStart
            ) {
                Text(
                    text = if (activeMove) "TOUCH-MOVE ACTIVE" else "LEFT MOVE ZONE (TAP & DRAG)",
                    style = MaterialTheme.typography.labelSmall,
                    color = TacticalEmerald.copy(alpha = 0.78f)
                )
            }
        }
        if (activeMove) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val ringRadius = 44.dp.toPx()
                val puckRadius = 18.dp.toPx()
                drawCircle(
                    color = TacticalEmerald.copy(alpha = 0.14f),
                    radius = ringRadius,
                    center = anchorPos
                )
                drawCircle(
                    color = TacticalEmerald.copy(alpha = 0.55f),
                    radius = ringRadius,
                    center = anchorPos,
                    style = Stroke(width = 1.8.dp.toPx())
                )
                drawLine(
                    color = TacticalEmerald.copy(alpha = 0.45f),
                    start = anchorPos,
                    end = thumbPos,
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = TacticalEmerald.copy(alpha = 0.48f),
                    radius = puckRadius,
                    center = thumbPos
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.75f),
                    radius = puckRadius,
                    center = thumbPos,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }
    }
}

/**
 * Right-side screen FPS mouse-like touch-look surface.
 * Converts 1:1 finger swipe velocity (dp/sec) with EMA smoothing and game deadzone compensation
 * into Right Thumbstick (RX, RY) output, gliding cleanly back to (0, 0) when the thumb pauses or lifts.
 */
@Composable
fun FpsRightLookZoneSurface(
    preset: ControllerPreset,
    engine: XInputControllerEngine?,
    showGuideOverlay: Boolean,
    antiDeadzone: Float = TouchMouseLookFilter.DEFAULT_ANTI_DEADZONE,
    modifier: Modifier = Modifier
) {
    if (!preset.fpsRightZoneEnabled) return

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val mouseLookFilter = remember { TouchMouseLookFilter() }
    var activeLook by remember { mutableStateOf(false) }

    val currentSensitivity by rememberUpdatedState(preset.fpsLookSensitivity)
    val currentInvertY by rememberUpdatedState(preset.invertRightY)
    val currentAntiDeadzone by rememberUpdatedState(antiDeadzone)
    val currentEngine by rememberUpdatedState(engine)
    val currentDoubleTapEnabled by rememberUpdatedState(
        preset.placementFor(ControlType.RIGHT_STICK).doubleTapButton != null
    )

    DisposableEffect(Unit) {
        onDispose {
            mouseLookFilter.reset()
            currentEngine?.updateFpsLookZoneStick(0f, 0f)
            currentEngine?.onStickDoubleTapRelease(ControlType.RIGHT_STICK)
        }
    }

    Box(
        modifier = modifier
            .pointerInput(preset.fpsRightZoneEnabled) {
                val doubleTapTracker = ZoneDoubleTapTracker(
                    tapSlopPx = ZONE_TAP_SLOP_DP.dp.toPx(),
                    doubleTapSlopPx = ZONE_DOUBLE_TAP_SLOP_DP.dp.toPx()
                )
                awaitPointerEventScope {
                    var activePointerId: PointerId? = null
                    var prevPos = Offset.Zero
                    var prevTimeMs = 0L
                    var vsyncJob: Job? = null

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        if (activePointerId == null) {
                            val down = event.changes.firstOrNull { it.pressed }
                            if (down != null) {
                                activePointerId = down.id
                                if (currentDoubleTapEnabled &&
                                    doubleTapTracker.onDown(down.id, down.position, down.uptimeMillis)
                                ) {
                                    currentEngine?.onStickDoubleTap(ControlType.RIGHT_STICK)
                                }
                                prevPos = down.position
                                prevTimeMs = down.uptimeMillis
                                activeLook = true
                                mouseLookFilter.onPointerDown(down.uptimeMillis)
                                currentEngine?.updateFpsLookZoneStick(0f, 0f)
                                vsyncJob?.cancel()
                                vsyncJob = scope.launch {
                                    var lastFrameNanos = 0L
                                    while (isActive && activePointerId != null) {
                                        withFrameNanos { frameNanos ->
                                            val dtMs = if (lastFrameNanos == 0L) {
                                                16.67f
                                            } else {
                                                ((frameNanos - lastFrameNanos) / 1_000_000f).coerceIn(1f, 50f)
                                            }
                                            lastFrameNanos = frameNanos
                                            val output = mouseLookFilter.stepFrame(
                                                dtMs = dtMs,
                                                sensitivity = currentSensitivity,
                                                antiDeadzone = currentAntiDeadzone
                                            )
                                            if (output != null) {
                                                val ry = if (currentInvertY) -output.second else output.second
                                                currentEngine?.updateFpsLookZoneStick(output.first, ry)
                                            }
                                        }
                                    }
                                }
                                down.consume()
                            }
                        } else {
                            val change = event.changes.firstOrNull { it.id == activePointerId }
                            if (change == null || !change.pressed) {
                                val liftedPointerId = activePointerId
                                activePointerId = null
                                val wasDoubleTap = if (liftedPointerId != null && change != null) {
                                    doubleTapTracker.onUp(
                                        pointerId = liftedPointerId,
                                        position = change.position,
                                        timeMs = change.uptimeMillis
                                    )
                                } else {
                                    doubleTapTracker.reset()
                                    false
                                }
                                vsyncJob?.cancel()
                                vsyncJob = null
                                mouseLookFilter.reset()
                                activeLook = false
                                currentEngine?.updateFpsLookZoneStick(0f, 0f)
                                if (wasDoubleTap) {
                                    currentEngine?.onStickDoubleTapRelease(ControlType.RIGHT_STICK)
                                }
                                change?.consume()
                            } else {
                                doubleTapTracker.onMove(change.id, change.position)
                                val deltaPx = change.position - prevPos
                                prevPos = change.position
                                val eventDtMs = (change.uptimeMillis - prevTimeMs).coerceIn(1L, 50L).toFloat()
                                prevTimeMs = change.uptimeMillis
                                mouseLookFilter.accumulateDelta(
                                    dxDp = deltaPx.x / density.density,
                                    dyDp = deltaPx.y / density.density,
                                    sensitivity = currentSensitivity,
                                    eventDtMs = eventDtMs
                                )
                                change.consume()
                            }
                        }
                    }
                }
            }
    ) {
        if (showGuideOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ElectricCyan.copy(alpha = if (activeLook) 0.09f else 0.04f))
                    .border(
                        width = 1.dp,
                        color = ElectricCyan.copy(alpha = if (activeLook) 0.45f else 0.22f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(10.dp),
                contentAlignment = Alignment.TopEnd
            ) {
                Text(
                    text = if (activeLook) "MOUSE-LOOK ACTIVE" else "FPS MOUSE-LOOK ZONE (SWIPE)",
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan.copy(alpha = 0.78f)
                )
            }
        }
    }
}
