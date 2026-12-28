package com.example.overlay

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.ButtonShape
import com.example.model.ControlEdgeFlush
import com.example.model.ControlPlacement
import com.example.model.ControlType
import com.example.model.ControllerPreset
import com.example.model.GridSnapper
import com.example.ui.gamepad.ControlDragHelper
import com.example.ui.gamepad.GamepadControlNode
import com.example.ui.gamepad.drawDragGrid
import com.example.ui.gamepad.drawEditorCenterLine
import com.example.ui.screens.ControlGlyphBadge
import com.example.ui.screens.SelectedControlOptionsPanel
import com.example.ui.screens.ShapeGlyphPreview
import com.example.ui.screens.ValueBadge
import com.example.ui.screens.cleanExpressiveSliderColors
import com.example.ui.theme.OverPadTheme
import com.example.xinput.TouchMouseLookFilter
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class OverlayEditorPanelSnap {
    LEFT,
    CENTER,
    RIGHT
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverlayGridEditorScreen(
    preset: ControllerPreset,
    antiDeadzone: Float = TouchMouseLookFilter.DEFAULT_ANTI_DEADZONE,
    onUpdateAntiDeadzone: (Float) -> Unit = {},
    onUpdatePreset: (ControllerPreset) -> Unit,
    onFinishEdit: () -> Unit
) {
    OverPadTheme {
        var selectedType by remember(preset.id) {
            mutableStateOf(preset.controls.firstOrNull { it.visible }?.type ?: ControlType.TRIGGER_RT)
        }
        var activeDragPlacement by remember { mutableStateOf<ControlPlacement?>(null) }
        var controlMenuExpanded by remember { mutableStateOf(false) }
        var showHiddenTray by rememberSaveable { mutableStateOf(false) }
        var selectedGroup by remember(preset.id) { mutableStateOf<Set<ControlType>>(emptySet()) }
        var marqueeRect by remember { mutableStateOf<Rect?>(null) }
        var dragCursor by remember { mutableStateOf<Offset?>(null) }
        var groupDragPlacements by remember {
            mutableStateOf<Map<ControlType, ControlPlacement>>(emptyMap())
        }

        val selectedPlacement = preset.placementFor(selectedType)
        val hiddenControls = remember(preset) {
            ControlType.entries
                .map { preset.placementFor(it) }
                .filter { !it.visible && it.type.canHide }
        }
        val density = LocalDensity.current
        val gridColor = MaterialTheme.colorScheme.primary
        val leftZoneColor = MaterialTheme.colorScheme.tertiary
        val rightZoneColor = MaterialTheme.colorScheme.secondary

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.62f))
        ) {
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }

            val latestPreset by rememberUpdatedState(preset)
            val latestSelectedType by rememberUpdatedState(selectedType)
            val latestWidthPx by rememberUpdatedState(widthPx)
            val latestHeightPx by rememberUpdatedState(heightPx)
            val latestOnUpdatePreset by rememberUpdatedState(onUpdatePreset)
            val latestSelectedGroup by rememberUpdatedState(selectedGroup)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            val touchSlopPx = viewConfiguration.touchSlop
                            val hit = ControlDragHelper.findHitControl(
                                touchX = down.position.x,
                                touchY = down.position.y,
                                controls = latestPreset.controls,
                                selectedControl = latestSelectedType,
                                canvasWidthPx = latestWidthPx,
                                canvasHeightPx = latestHeightPx,
                                effectiveScaleMultiplier = 1f,
                                densityPx = density.density
                            )

                            if (hit == null) {
                                // Drag on empty space draws a marquee for a temporary group.
                                val origin = down.position
                                var hasCrossedSlop = false
                                var selectionRect: ControlDragHelper.SelectionRect? = null
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null || !change.pressed) {
                                            change?.consume()
                                            break
                                        }
                                        change.consume()
                                        val totalDelta = change.position - origin
                                        if (!hasCrossedSlop &&
                                            hypot(totalDelta.x, totalDelta.y) >= touchSlopPx
                                        ) {
                                            hasCrossedSlop = true
                                        }
                                        if (hasCrossedSlop) {
                                            val rect = ControlDragHelper.SelectionRect.fromPoints(
                                                origin.x,
                                                origin.y,
                                                change.position.x,
                                                change.position.y
                                            )
                                            selectionRect = rect
                                            marqueeRect = Rect(rect.left, rect.top, rect.right, rect.bottom)
                                        }
                                    }
                                } finally {
                                    val finalRect = selectionRect
                                    if (hasCrossedSlop && finalRect != null) {
                                        val hits = ControlDragHelper.marqueeHitControls(
                                            rect = finalRect,
                                            controls = latestPreset.controls,
                                            canvasWidthPx = latestWidthPx,
                                            canvasHeightPx = latestHeightPx,
                                            effectiveScaleMultiplier = 1f,
                                            densityPx = density.density
                                        )
                                        selectedGroup = hits.map { it.type }.toSet()
                                    } else {
                                        selectedGroup = emptySet()
                                    }
                                    marqueeRect = null
                                }
                                return@awaitEachGesture
                            }

                            down.consume()
                            selectedType = hit.type

                            val groupAtStart = latestSelectedGroup
                            val draggingGroup = hit.type in groupAtStart
                            if (!draggingGroup) {
                                selectedGroup = emptySet()
                            }
                            val groupStarts = if (draggingGroup) {
                                latestPreset.controls.filter {
                                    it.type in groupAtStart && it.visible
                                }
                            } else {
                                emptyList()
                            }

                            var hasCrossedSlop = false
                            var releasedCleanly = false
                            var lastCommitted: Map<ControlType, ControlPlacement>? = null
                            var currentPlacements: Map<ControlType, ControlPlacement> =
                                mapOf(hit.type to hit)
                            if (draggingGroup) {
                                groupDragPlacements = groupStarts.associate { it.type to it }
                            }

                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        change?.consume()
                                        releasedCleanly = change != null
                                        break
                                    }
                                    change.consume()
                                    val totalDelta = change.position - down.position
                                    if (!hasCrossedSlop && hypot(totalDelta.x, totalDelta.y) >= touchSlopPx) {
                                        hasCrossedSlop = true
                                    }
                                    if (hasCrossedSlop) {
                                        val moved = if (draggingGroup) {
                                            ControlDragHelper.computeGroupDraggedPlacements(
                                                starts = groupStarts,
                                                leaderType = hit.type,
                                                totalDeltaXPx = totalDelta.x,
                                                totalDeltaYPx = totalDelta.y,
                                                canvasWidthPx = latestWidthPx,
                                                canvasHeightPx = latestHeightPx,
                                                densityPx = density.density,
                                                effectiveScaleMultiplier = 1f
                                            )
                                        } else {
                                            mapOf(
                                                hit.type to ControlDragHelper.computeDraggedPlacement(
                                                    start = hit,
                                                    totalDeltaXPx = totalDelta.x,
                                                    totalDeltaYPx = totalDelta.y,
                                                    canvasWidthPx = latestWidthPx,
                                                    canvasHeightPx = latestHeightPx,
                                                    densityPx = density.density,
                                                    effectiveScaleMultiplier = 1f,
                                                    neighbors = latestPreset.controls.filter {
                                                        it.visible && it.type != hit.type
                                                    }
                                                )
                                            )
                                        }
                                        currentPlacements = moved
                                        activeDragPlacement = moved[hit.type] ?: hit
                                        dragCursor = change.position
                                        if (draggingGroup) {
                                            groupDragPlacements = moved
                                        }
                                        if (moved != lastCommitted) {
                                            lastCommitted = moved
                                            var updated = latestPreset
                                            moved.values.forEach { updated = updated.updatePlacement(it) }
                                            latestOnUpdatePreset(updated)
                                        }
                                    }
                                }
                            } finally {
                                if (hasCrossedSlop) {
                                    var updated = latestPreset
                                    currentPlacements.values.forEach { updated = updated.updatePlacement(it) }
                                    latestOnUpdatePreset(updated)
                                }
                                groupDragPlacements = emptyMap()
                                dragCursor = null
                                activeDragPlacement = null
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val splitX = GridSnapper.snapTouchSplit(preset.leftTouchSplit)
                    val splitPx = size.width * splitX
                    if (preset.leftMoveZoneEnabled) {
                        drawRect(
                            color = leftZoneColor.copy(alpha = 0.055f),
                            topLeft = Offset.Zero,
                            size = Size(splitPx, size.height)
                        )
                    }
                    if (preset.fpsRightZoneEnabled) {
                        drawRect(
                            color = rightZoneColor.copy(alpha = 0.055f),
                            topLeft = Offset(splitPx, 0f),
                            size = Size(size.width - splitPx, size.height)
                        )
                    }
                    if (preset.leftMoveZoneEnabled || preset.fpsRightZoneEnabled) {
                        drawLine(
                            color = gridColor.copy(alpha = 0.35f),
                            start = Offset(splitPx, 0f),
                            end = Offset(splitPx, size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    drawEditorCenterLine(
                        gridColor = gridColor,
                        strokeWidthPx = 1.dp.toPx()
                    )
                    activeDragPlacement?.let { dragged ->
                        drawDragGrid(
                            dragged = dragged,
                            density = density.density,
                            scaleMultiplier = 1f,
                            cursor = dragCursor,
                            gridColor = gridColor,
                            strokeWidthPx = 0.8.dp.toPx()
                        )
                    }
                }

                val renderedControls = preset.controls.mapNotNull { placement ->
                    if (preset.isControlRendered(placement) || placement.type == selectedType) {
                        val rendered = activeDragPlacement?.takeIf { it.type == placement.type }
                            ?: groupDragPlacements[placement.type]
                            ?: placement
                        rendered to rendered.resolveBoundsPx(
                            canvasWidthPx = widthPx,
                            canvasHeightPx = heightPx,
                            density = density.density,
                            scaleMultiplier = 1f
                        )
                    } else {
                        null
                    }
                }
                val allBounds = renderedControls.map { it.second }
                renderedControls.forEach { (rendered, bounds) ->
                    Box(
                        modifier = Modifier.offset { IntOffset(bounds.left, bounds.top) }
                    ) {
                        GamepadControlNode(
                            placement = rendered,
                            preset = preset,
                            engine = null,
                            interactive = false,
                            isSelectedInEditor = selectedType == rendered.type ||
                                rendered.type in selectedGroup,
                            isGroupedInEditor = selectedGroup.size > 1 &&
                                rendered.type in selectedGroup,
                            renderWidthDp = (bounds.width / density.density).dp,
                            renderHeightDp = (bounds.height / density.density).dp,
                            flushEdges = ControlEdgeFlush.between(
                                bounds = bounds,
                                canvasWidthPx = widthPx,
                                canvasHeightPx = heightPx,
                                neighbors = allBounds
                            )
                        )
                    }
                }

                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (selectedGroup.isNotEmpty()) {
                        var minLeft = Float.MAX_VALUE
                        var minTop = Float.MAX_VALUE
                        var maxRight = Float.MIN_VALUE
                        var maxBottom = Float.MIN_VALUE
                        var found = false
                        preset.controls.forEach { placement ->
                            if (placement.type in selectedGroup && placement.visible) {
                                val rendered = activeDragPlacement?.takeIf { it.type == placement.type }
                                    ?: groupDragPlacements[placement.type]
                                    ?: placement
                                val bounds = rendered.resolveBoundsPx(
                                    canvasWidthPx = widthPx,
                                    canvasHeightPx = heightPx,
                                    density = density.density,
                                    scaleMultiplier = 1f
                                )
                                minLeft = minOf(minLeft, bounds.left.toFloat())
                                minTop = minOf(minTop, bounds.top.toFloat())
                                maxRight = maxOf(maxRight, (bounds.left + bounds.width).toFloat())
                                maxBottom = maxOf(maxBottom, (bounds.top + bounds.height).toFloat())
                                found = true
                            }
                        }
                        if (found) {
                            val pad = 4.dp.toPx()
                            drawRoundRect(
                                color = gridColor.copy(alpha = 0.75f),
                                topLeft = Offset(minLeft - pad, minTop - pad),
                                size = Size(
                                    maxRight - minLeft + pad * 2f,
                                    maxBottom - minTop + pad * 2f
                                ),
                                cornerRadius = CornerRadius(10.dp.toPx()),
                                style = Stroke(width = 1.5.dp.toPx())
                            )
                        }
                    }
                    marqueeRect?.let { rect ->
                        drawRect(
                            color = gridColor.copy(alpha = 0.14f),
                            topLeft = Offset(rect.left, rect.top),
                            size = Size(rect.width, rect.height)
                        )
                        drawRect(
                            color = gridColor.copy(alpha = 0.9f),
                            topLeft = Offset(rect.left, rect.top),
                            size = Size(rect.width, rect.height),
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }
                }
            }

            val panelMargin = 16.dp
            val panelWidth = if (maxWidth > maxHeight) {
                // In landscape, cap the draggable settings modal to 1/3 of the screen width.
                minOf(420.dp, maxWidth / 3)
            } else {
                minOf(420.dp, (maxWidth - panelMargin * 2).coerceAtLeast(0.dp))
            }
            val panelTravelPx = with(density) {
                (maxWidth - panelWidth - panelMargin * 2).coerceAtLeast(0.dp).toPx()
            }
            var panelSnap by rememberSaveable { mutableStateOf(OverlayEditorPanelSnap.CENTER) }
            var panelDragOffsetPx by remember { mutableStateOf(0f) }
            var isDraggingPanel by remember { mutableStateOf(false) }
            val panelBaseOffsetPx = when (panelSnap) {
                OverlayEditorPanelSnap.LEFT -> -panelTravelPx / 2f
                OverlayEditorPanelSnap.CENTER -> 0f
                OverlayEditorPanelSnap.RIGHT -> panelTravelPx / 2f
            }
            val panelVisualOffsetPx = (panelBaseOffsetPx + panelDragOffsetPx)
                .coerceIn(-panelTravelPx / 2f, panelTravelPx / 2f)
            val animatedPanelOffsetPx by animateFloatAsState(
                targetValue = panelVisualOffsetPx,
                animationSpec = if (isDraggingPanel) {
                    snap()
                } else {
                    spring(stiffness = Spring.StiffnessMediumLow)
                },
                label = "overlay_editor_panel_offset"
            )
            val settlePanelSnap = {
                val settled = (panelBaseOffsetPx + panelDragOffsetPx)
                    .coerceIn(-panelTravelPx / 2f, panelTravelPx / 2f)
                panelSnap = when {
                    settled <= -panelTravelPx / 4f -> OverlayEditorPanelSnap.LEFT
                    settled >= panelTravelPx / 4f -> OverlayEditorPanelSnap.RIGHT
                    else -> OverlayEditorPanelSnap.CENTER
                }
                panelDragOffsetPx = 0f
                isDraggingPanel = false
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .offset { IntOffset(animatedPanelOffsetPx.roundToInt(), 0) }
                    .padding(start = panelMargin, end = panelMargin, top = 10.dp, bottom = 10.dp)
                    .width(panelWidth)
                    .heightIn(max = maxHeight - 24.dp)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = true).consume()
                        }
                    },
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.95f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 8.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Top drag handle: drag horizontally to snap Left, Center, or Right.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 28.dp)
                            .pointerInput(panelTravelPx, panelSnap) {
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        isDraggingPanel = true
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        val current = panelBaseOffsetPx + panelDragOffsetPx
                                        val next = (current + dragAmount)
                                            .coerceIn(-panelTravelPx / 2f, panelTravelPx / 2f)
                                        panelDragOffsetPx = next - panelBaseOffsetPx
                                    },
                                    onDragEnd = {
                                        settlePanelSnap()
                                    },
                                    onDragCancel = {
                                        panelDragOffsetPx = 0f
                                        isDraggingPanel = false
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(44.dp)
                                .height(4.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(50)
                                )
                        )
                    }

                    // Header row: selected control badge, hidden pill, Done
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                Surface(
                                    onClick = { controlMenuExpanded = true },
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 40.dp)
                                        .testTag("overlay_editor_control_dropdown")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ControlGlyphBadge(
                                            controlType = selectedType,
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            badgeSize = 28.dp,
                                            iconSize = 14.dp
                                        )
                                        Text(
                                            text = selectedType.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = "Select control",
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = controlMenuExpanded,
                                    onDismissRequest = { controlMenuExpanded = false }
                                ) {
                                    ControlType.entries.forEach { control ->
                                        val placement = preset.placementFor(control)
                                        DropdownMenuItem(
                                            text = {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Text(text = control.displayName)
                                                    if (!placement.visible) {
                                                        Text(
                                                            text = "Hidden",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            },
                                            onClick = {
                                                controlMenuExpanded = false
                                                selectedType = control
                                                selectedGroup = emptySet()
                                            },
                                            modifier = Modifier.testTag(
                                                "overlay_editor_control_option_${control.name.lowercase()}"
                                            )
                                        )
                                    }
                                }
                            }
                            if (panelWidth >= 340.dp) {
                                ValueBadge(text = "${selectedPlacement.effectiveHeightDp().roundToInt()} dp")
                            }
                            if (selectedGroup.size > 1) {
                                ValueBadge(text = "${selectedGroup.size} grouped")
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (hiddenControls.isNotEmpty()) {
                                Surface(
                                    onClick = { showHiddenTray = !showHiddenTray },
                                    shape = RoundedCornerShape(50),
                                    color = if (showHiddenTray) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    contentColor = if (showHiddenTray) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.VisibilityOff,
                                            contentDescription = "Hidden controls",
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "${hiddenControls.size}",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = onFinishEdit,
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                modifier = Modifier.heightIn(min = 38.dp)
                            ) {
                                Text("Done", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    // Inline Hidden Controls Tray (safe inside Service WindowManager overlay)
                    AnimatedVisibility(
                        visible = showHiddenTray && hiddenControls.isNotEmpty(),
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Hidden Controls (tap to restore)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    hiddenControls.forEach { placement ->
                                        Surface(
                                            onClick = {
                                                onUpdatePreset(preset.updatePlacement(placement.copy(visible = true)))
                                                selectedType = placement.type
                                                if (hiddenControls.size <= 1) {
                                                    showHiddenTray = false
                                                }
                                            },
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Visibility,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = placement.type.shortLabel,
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Vertical scrolling options for the selected control, same as the in-app editor.
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        SelectedControlOptionsPanel(
                            preset = preset,
                            selectedControl = selectedType,
                            antiDeadzone = antiDeadzone,
                            onUpdateAntiDeadzone = onUpdateAntiDeadzone,
                            onUpdatePreset = onUpdatePreset
                        )
                    }
                }
            }
        }
    }
}
