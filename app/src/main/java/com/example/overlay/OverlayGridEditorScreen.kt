package com.example.overlay

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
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
import com.example.ui.screens.ControlGlyphBadge
import com.example.ui.screens.ShapeGlyphPreview
import com.example.ui.screens.ValueBadge
import com.example.ui.screens.cleanExpressiveSliderColors
import com.example.ui.theme.OverPadTheme
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class OverlayEditorTab(
    val label: String,
    val icon: ImageVector
) {
    CONTROL("Control", Icons.Default.TouchApp),
    GRID("Grid", Icons.Default.GridOn)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverlayGridEditorScreen(
    preset: ControllerPreset,
    onUpdatePreset: (ControllerPreset) -> Unit,
    onFinishEdit: () -> Unit
) {
    OverPadTheme {
        var selectedType by remember(preset.id) {
            mutableStateOf(preset.controls.firstOrNull { it.visible }?.type ?: ControlType.TRIGGER_RT)
        }
        var activeDragPlacement by remember { mutableStateOf<ControlPlacement?>(null) }
        var toolbarDockedBottom by rememberSaveable { mutableStateOf(false) }
        var activeTab by rememberSaveable { mutableStateOf(OverlayEditorTab.CONTROL) }
        var showHiddenTray by rememberSaveable { mutableStateOf(false) }
        var selectedGroup by remember(preset.id) { mutableStateOf<Set<ControlType>>(emptySet()) }
        var marqueeRect by remember { mutableStateOf<Rect?>(null) }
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
                            activeDragPlacement = hit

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
                                                    effectiveScaleMultiplier = 1f
                                                )
                                            )
                                        }
                                        currentPlacements = moved
                                        activeDragPlacement = moved[hit.type] ?: hit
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
                                } else if (releasedCleanly) {
                                    activeTab = OverlayEditorTab.CONTROL
                                }
                                groupDragPlacements = emptyMap()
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
                    val stepPx = GridSnapper.GRID_STEP_DP.dp.toPx()
                    if (stepPx > 0f) {
                        val strokePx = 1.dp.toPx()
                        var x = 0f
                        while (x <= size.width / 2f + 0.5f) {
                            drawLine(
                                color = gridColor.copy(alpha = 0.14f),
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = strokePx
                            )
                            x += stepPx
                        }
                        var rightX = size.width
                        while (rightX >= size.width / 2f - 0.5f) {
                            drawLine(
                                color = gridColor.copy(alpha = 0.14f),
                                start = Offset(rightX, 0f),
                                end = Offset(rightX, size.height),
                                strokeWidth = strokePx
                            )
                            rightX -= stepPx
                        }
                        var y = size.height
                        while (y >= -0.5f) {
                            drawLine(
                                color = gridColor.copy(alpha = 0.14f),
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = strokePx
                            )
                            y -= stepPx
                        }
                    }
                    activeDragPlacement?.let { dragged ->
                        val bounds = dragged.resolveBoundsPx(
                            canvasWidthPx = size.width,
                            canvasHeightPx = size.height,
                            density = density.density,
                            scaleMultiplier = 1f
                        )
                        val cx = bounds.centerX
                        val cy = bounds.centerY
                        drawLine(
                            color = gridColor.copy(alpha = 0.44f),
                            start = Offset(cx, 0f),
                            end = Offset(cx, size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                        drawLine(
                            color = gridColor.copy(alpha = 0.44f),
                            start = Offset(0f, cy),
                            end = Offset(size.width, cy),
                            strokeWidth = 1.dp.toPx()
                        )
                        drawCircle(
                            color = gridColor.copy(alpha = 0.90f),
                            radius = 4.dp.toPx(),
                            center = Offset(cx, cy)
                        )
                    }
                }

                val renderedControls = preset.controls.mapNotNull { placement ->
                    if (placement.visible || placement.type == selectedType) {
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

            Surface(
                modifier = Modifier
                    .align(if (toolbarDockedBottom) Alignment.BottomCenter else Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(
                        top = if (toolbarDockedBottom) 0.dp else 10.dp,
                        bottom = if (toolbarDockedBottom) 10.dp else 0.dp,
                        start = 16.dp,
                        end = 16.dp
                    )
                    .widthIn(max = 560.dp)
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
                    // Header row: Dock button, selected control badge, hidden pill, Done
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
                            IconButton(
                                onClick = { toolbarDockedBottom = !toolbarDockedBottom },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = if (toolbarDockedBottom) {
                                        Icons.Default.VerticalAlignTop
                                    } else {
                                        Icons.Default.VerticalAlignBottom
                                    },
                                    contentDescription = if (toolbarDockedBottom) "Dock toolbar at top" else "Dock toolbar at bottom",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            ControlGlyphBadge(
                                controlType = selectedType,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                badgeSize = 32.dp,
                                iconSize = 16.dp
                            )
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = selectedType.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            ValueBadge(text = "${selectedPlacement.effectiveHeightDp().roundToInt()} dp")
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
                                                activeTab = OverlayEditorTab.CONTROL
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

                    // Compact 2-Tab Mode Bar: Control | Grid
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OverlayEditorTab.entries.forEachIndexed { index, tab ->
                                val isSelected = tab == activeTab
                                val isFirst = index == 0
                                val isLast = index == OverlayEditorTab.entries.lastIndex
                                val startCorner by animateDpAsState(
                                    targetValue = if (isSelected || isFirst) 20.dp else 8.dp,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "overlay_tab_start_${tab.name}"
                                )
                                val endCorner by animateDpAsState(
                                    targetValue = if (isSelected || isLast) 20.dp else 8.dp,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "overlay_tab_end_${tab.name}"
                                )
                                val bg by animateColorAsState(
                                    targetValue = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        Color.Transparent
                                    },
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "overlay_tab_bg_${tab.name}"
                                )
                                val fg by animateColorAsState(
                                    targetValue = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "overlay_tab_fg_${tab.name}"
                                )
                                val tabShape = RoundedCornerShape(
                                    topStart = startCorner,
                                    bottomStart = startCorner,
                                    topEnd = endCorner,
                                    bottomEnd = endCorner
                                )

                                Surface(
                                    shape = tabShape,
                                    color = bg,
                                    contentColor = fg,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(tabShape)
                                        .clickable { activeTab = tab }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(tab.icon, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(tab.label, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = activeTab,
                        transitionSpec = {
                            fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) togetherWith
                                fadeOut(spring(stiffness = Spring.StiffnessMedium))
                        },
                        label = "overlay_editor_tab_content"
                    ) { tab ->
                        when (tab) {
                            OverlayEditorTab.CONTROL -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "Size",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Slider(
                                            value = GridSnapper.snapScale(selectedPlacement.scale),
                                            onValueChange = { raw ->
                                                onUpdatePreset(
                                                    preset.updatePlacement(
                                                        selectedPlacement.copy(scale = GridSnapper.snapScale(raw))
                                                    )
                                                )
                                            },
                                            valueRange = GridSnapper.MIN_SCALE..GridSnapper.MAX_SCALE,
                                            steps = GridSnapper.SCALE_SLIDER_STEPS,
                                            colors = cleanExpressiveSliderColors(),
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (selectedType.canHide) {
                                            val visible = selectedPlacement.visible
                                            Surface(
                                                onClick = {
                                                    onUpdatePreset(
                                                        preset.updatePlacement(
                                                            selectedPlacement.copy(visible = !visible)
                                                        )
                                                    )
                                                },
                                                shape = RoundedCornerShape(50),
                                                color = if (visible) {
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                                },
                                                contentColor = if (visible) {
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
                                                        imageVector = if (visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = if (visible) "Shown" else "Hidden",
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (selectedType.supportsShape || selectedType.supportsToggle) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (selectedType.supportsShape) {
                                                val currentShape = selectedPlacement.resolvedShape()
                                                Row(
                                                    modifier = Modifier.weight(1f),
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    ButtonShape.entries.forEachIndexed { index, shapeOption ->
                                                        val isSelected = currentShape == shapeOption
                                                        val isFirst = index == 0
                                                        val isLast = index == ButtonShape.entries.lastIndex
                                                        val startCorner = if (isSelected || isFirst) 16.dp else 6.dp
                                                        val endCorner = if (isSelected || isLast) 16.dp else 6.dp
                                                        val pillShape = RoundedCornerShape(
                                                            topStart = startCorner,
                                                            bottomStart = startCorner,
                                                            topEnd = endCorner,
                                                            bottomEnd = endCorner
                                                        )
                                                        Surface(
                                                            shape = pillShape,
                                                            color = if (isSelected) {
                                                                MaterialTheme.colorScheme.primaryContainer
                                                            } else {
                                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                                            },
                                                            contentColor = if (isSelected) {
                                                                MaterialTheme.colorScheme.onPrimaryContainer
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurfaceVariant
                                                            },
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .clip(pillShape)
                                                                .clickable {
                                                                    onUpdatePreset(
                                                                        preset.updatePlacement(
                                                                            selectedPlacement.copy(shape = shapeOption)
                                                                        )
                                                                    )
                                                                }
                                                        ) {
                                                            Box(
                                                                modifier = Modifier.padding(vertical = 8.dp),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                ShapeGlyphPreview(
                                                                    shape = shapeOption,
                                                                    color = if (isSelected) {
                                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                                    } else {
                                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            if (selectedType.supportsToggle) {
                                                Surface(
                                                    onClick = {
                                                        onUpdatePreset(
                                                            preset.updatePlacement(
                                                                selectedPlacement.copy(
                                                                    toggleable = !selectedPlacement.toggleable
                                                                )
                                                            )
                                                        )
                                                    },
                                                    shape = RoundedCornerShape(50),
                                                    color = if (selectedPlacement.toggleable) {
                                                        MaterialTheme.colorScheme.primaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                                    },
                                                    contentColor = if (selectedPlacement.toggleable) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                ) {
                                                    Text(
                                                        text = if (selectedPlacement.toggleable) "Toggle On" else "Hold",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            OverlayEditorTab.GRID -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Grid",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = "Snaps to edges and bottom",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    ValueBadge(text = "${GridSnapper.GRID_STEP_DP.roundToInt()} dp")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
