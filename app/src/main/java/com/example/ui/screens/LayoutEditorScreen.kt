package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.ControlEdgeFlush
import com.example.model.ControlPlacement
import com.example.model.ControlType
import com.example.model.ControllerPreset
import com.example.model.GridSnapper
import com.example.ui.gamepad.ControlDragHelper
import com.example.ui.gamepad.GamepadControlNode
import com.example.xinput.TouchMouseLookFilter
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayoutEditorScreen(
    presets: List<ControllerPreset>,
    editingPresetId: String,
    selectedControl: ControlType,
    antiDeadzone: Float = TouchMouseLookFilter.DEFAULT_ANTI_DEADZONE,
    onUpdateAntiDeadzone: (Float) -> Unit = {},
    onSelectPresetToEdit: (String) -> Unit = {},
    onSelectControl: (ControlType) -> Unit,
    onUpdatePreset: (ControllerPreset) -> Unit,
    onDuplicatePreset: (ControllerPreset, String) -> Unit,
    onResetBuiltInPreset: (String) -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
    onExportPreset: ((presetId: String, uri: Uri) -> Unit)? = null,
    onNavigateBack: (() -> Unit)? = null
) {
    val preset = presets.firstOrNull { it.id == editingPresetId } ?: presets.firstOrNull() ?: return
    val selectedPlacement = preset.placementFor(selectedControl)
    val context = LocalContext.current
    val landscapeAspectRatio = remember(context) { ControlDragHelper.deviceLandscapeAspectRatio(context) }

    var showDuplicateDialog by remember { mutableStateOf(false) }
    var duplicateName by remember { mutableStateOf("") }
    var showHiddenSheet by remember { mutableStateOf(false) }
    var activeSection by rememberSaveable { mutableStateOf(EditorSection.BUTTONS) }
    var activeDragPlacement by remember { mutableStateOf<ControlPlacement?>(null) }

    val hiddenControls = remember(preset) {
        ControlType.entries
            .map { preset.placementFor(it) }
            .filter { !it.visible && it.type.canHide }
    }

    val currentPresetId by rememberUpdatedState(preset.id)
    val exportPresetLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            onExportPreset?.invoke(currentPresetId, uri)
        }
    }

    if (onNavigateBack != null) {
        BackHandler(onBack = onNavigateBack)
    }

    if (showDuplicateDialog) {
        AlertDialog(
            onDismissRequest = { showDuplicateDialog = false },
            title = { Text("Save Preset Copy") },
            text = {
                OutlinedTextField(
                    value = duplicateName,
                    onValueChange = { duplicateName = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onDuplicatePreset(preset, duplicateName.ifBlank { "${preset.name} Custom" })
                    showDuplicateDialog = false
                }) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDuplicateDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showHiddenSheet && hiddenControls.isNotEmpty()) {
        HiddenControlsBottomSheet(
            hiddenControls = hiddenControls,
            onShowControl = { type ->
                val target = preset.placementFor(type)
                onUpdatePreset(preset.updatePlacement(target.copy(visible = true)))
                onSelectControl(type)
                activeSection = sectionForControl(type)
                if (hiddenControls.size <= 1) {
                    showHiddenSheet = false
                }
            },
            onInspectGhostControl = { type ->
                onSelectControl(type)
                activeSection = sectionForControl(type)
                showHiddenSheet = false
            },
            onDismiss = { showHiddenSheet = false }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (onNavigateBack != null) {
            TopAppBar(
                title = {
                    Text(
                        text = preset.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                windowInsets = WindowInsets(0),
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (onExportPreset != null) {
                        IconButton(
                            onClick = {
                                val slug = preset.name.lowercase()
                                    .replace(Regex("[^a-z0-9]+"), "-")
                                    .trim('-')
                                    .ifBlank { "profile" }
                                exportPresetLauncher.launch("overpad-$slug.json")
                            },
                            modifier = Modifier.testTag("export_preset_button")
                        ) {
                            Icon(Icons.Default.FileUpload, contentDescription = "Export profile")
                        }
                    }
                    IconButton(
                        onClick = {
                            duplicateName = "${preset.name} Custom"
                            showDuplicateDialog = true
                        },
                        modifier = Modifier.testTag("duplicate_preset_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate preset")
                    }
                    if (preset.isBuiltIn) {
                        IconButton(
                            onClick = { onResetBuiltInPreset(preset.id) },
                            modifier = Modifier.testTag("reset_preset_button")
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = "Reset preset")
                        }
                    } else {
                        IconButton(
                            onClick = {
                                onDeleteCustomPreset(preset.id)
                                onNavigateBack()
                            },
                            modifier = Modifier.testTag("delete_preset_button")
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete preset",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWideTwoPane = maxWidth >= 700.dp
            val pagerState = rememberPagerState(
                initialPage = activeSection.ordinal,
                pageCount = { EditorSection.entries.size }
            )

            LaunchedEffect(pagerState) {
                snapshotFlow { pagerState.settledPage }.collect { page ->
                    val section = EditorSection.entries.getOrNull(page) ?: return@collect
                    if (section != activeSection) {
                        activeSection = section
                    }
                }
            }
            LaunchedEffect(activeSection) {
                val targetPage = activeSection.ordinal
                if (pagerState.settledPage != targetPage) {
                    pagerState.animateScrollToPage(targetPage)
                }
            }

            val pagedContent: @Composable (Modifier) -> Unit = { contentModifier ->
                EditorPagedContent(
                    modifier = contentModifier,
                    pagerState = pagerState,
                    activeSection = activeSection,
                    onSelectSection = { activeSection = it },
                    preset = preset,
                    selectedControl = selectedControl,
                    selectedPlacement = selectedPlacement,
                    antiDeadzone = antiDeadzone,
                    onSelectControl = onSelectControl,
                    onUpdateAntiDeadzone = onUpdateAntiDeadzone,
                    onUpdatePreset = onUpdatePreset
                )
            }

            if (isWideTwoPane) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1.15f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.Center
                    ) {
                        EditorCanvasStage(
                            preset = preset,
                            selectedControl = selectedControl,
                            selectedPlacement = selectedPlacement,
                            landscapeAspectRatio = landscapeAspectRatio,
                            activeDragPlacement = activeDragPlacement,
                            hiddenControlsCount = hiddenControls.size,
                            onDragPlacementChanged = { activeDragPlacement = it },
                            onSelectControl = onSelectControl,
                            onTapControlToInspect = { type -> activeSection = sectionForControl(type) },
                            onUpdatePreset = onUpdatePreset,
                            onOpenHiddenControls = { showHiddenSheet = true }
                        )
                    }

                    pagedContent(
                        Modifier
                            .weight(1f)
                            .widthIn(max = 460.dp)
                            .fillMaxHeight()
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Spacer(Modifier.height(2.dp))

                    EditorCanvasStage(
                        preset = preset,
                        selectedControl = selectedControl,
                        selectedPlacement = selectedPlacement,
                        landscapeAspectRatio = landscapeAspectRatio,
                        activeDragPlacement = activeDragPlacement,
                        hiddenControlsCount = hiddenControls.size,
                        onDragPlacementChanged = { activeDragPlacement = it },
                        onSelectControl = onSelectControl,
                        onTapControlToInspect = { type -> activeSection = sectionForControl(type) },
                        onUpdatePreset = onUpdatePreset,
                        onOpenHiddenControls = { showHiddenSheet = true },
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .widthIn(max = 680.dp)
                            .align(Alignment.CenterHorizontally)
                    )

                    pagedContent(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorPagedContent(
    pagerState: PagerState,
    activeSection: EditorSection,
    onSelectSection: (EditorSection) -> Unit,
    preset: ControllerPreset,
    selectedControl: ControlType,
    selectedPlacement: ControlPlacement,
    antiDeadzone: Float,
    onSelectControl: (ControlType) -> Unit,
    onUpdateAntiDeadzone: (Float) -> Unit,
    onUpdatePreset: (ControllerPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = false,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { page ->
            val section = EditorSection.entries[page]
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = 4.dp, bottom = 24.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                ) {
                    EditorSectionContent(
                        section = section,
                        preset = preset,
                        selectedControl = selectedControl,
                        selectedPlacement = selectedPlacement,
                        antiDeadzone = antiDeadzone,
                        onSelectControl = onSelectControl,
                        onUpdateAntiDeadzone = onUpdateAntiDeadzone,
                        onUpdatePreset = onUpdatePreset
                    )
                }
            }
        }

        EditorBottomNav(
            selected = activeSection,
            onSelect = onSelectSection
        )
    }
}

@Composable
private fun EditorSectionContent(
    section: EditorSection,
    preset: ControllerPreset,
    selectedControl: ControlType,
    selectedPlacement: ControlPlacement,
    antiDeadzone: Float,
    onSelectControl: (ControlType) -> Unit,
    onUpdateAntiDeadzone: (Float) -> Unit,
    onUpdatePreset: (ControllerPreset) -> Unit
) {
    when (section) {
        EditorSection.BUTTONS -> ButtonsPanel(
            preset = preset,
            selectedControl = selectedControl,
            onUpdatePreset = onUpdatePreset
        )

        EditorSection.STICKS -> SticksPanel(
            preset = preset,
            antiDeadzone = antiDeadzone,
            onUpdateAntiDeadzone = onUpdateAntiDeadzone,
            onUpdatePreset = onUpdatePreset
        )

        EditorSection.CANVAS -> CanvasPanel(
            preset = preset,
            onUpdatePreset = onUpdatePreset
        )
    }
}

@Composable
private fun EditorCanvasStage(
    preset: ControllerPreset,
    selectedControl: ControlType,
    selectedPlacement: ControlPlacement,
    landscapeAspectRatio: Float,
    activeDragPlacement: ControlPlacement?,
    hiddenControlsCount: Int,
    onDragPlacementChanged: (ControlPlacement?) -> Unit,
    onSelectControl: (ControlType) -> Unit,
    onTapControlToInspect: (ControlType) -> Unit,
    onUpdatePreset: (ControllerPreset) -> Unit,
    onOpenHiddenControls: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedGroup by remember(preset.id) { mutableStateOf<Set<ControlType>>(emptySet()) }
    var marqueeRect by remember { mutableStateOf<Rect?>(null) }
    var groupDragPlacements by remember {
        mutableStateOf<Map<ControlType, ControlPlacement>>(emptyMap())
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GridOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "${GridSnapper.GRID_STEP_DP.roundToInt()} dp grid",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    val displayPlacement = activeDragPlacement?.takeIf { it.type == selectedControl }
                        ?: selectedPlacement
                    val sideLabel = if (displayPlacement.anchorRight) "R" else "L"
                    val xDp = (displayPlacement.xSteps * GridSnapper.GRID_STEP_DP).roundToInt()
                    val bottomDp = (displayPlacement.bottomSteps * GridSnapper.GRID_STEP_DP).roundToInt()
                    Text(
                        text = "$sideLabel $xDp · B $bottomDp dp",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (selectedGroup.size > 1) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "${selectedGroup.size} grouped",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                if (hiddenControlsCount > 0) {
                    Surface(
                        onClick = onOpenHiddenControls,
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .heightIn(min = 32.dp)
                            .testTag("hidden_controls_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VisibilityOff,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "$hiddenControlsCount hidden",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }

            val density = LocalDensity.current
            val gridColor = MaterialTheme.colorScheme.primary
            val leftZoneColor = MaterialTheme.colorScheme.tertiary
            val zoneColor = MaterialTheme.colorScheme.secondary

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(landscapeAspectRatio)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .border(
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        RoundedCornerShape(18.dp)
                    )
            ) {
                val widthPx = with(density) { maxWidth.toPx() }
                val heightPx = with(density) { maxHeight.toPx() }
                val canvasScale = (maxWidth / 760.dp).coerceIn(0.45f, 0.95f)

                val latestPreset by rememberUpdatedState(preset)
                val latestSelectedControl by rememberUpdatedState(selectedControl)
                val latestWidthPx by rememberUpdatedState(widthPx)
                val latestHeightPx by rememberUpdatedState(heightPx)
                val latestCanvasScale by rememberUpdatedState(canvasScale)
                val latestOnSelectControl by rememberUpdatedState(onSelectControl)
                val latestOnTapControlToInspect by rememberUpdatedState(onTapControlToInspect)
                val latestOnUpdatePreset by rememberUpdatedState(onUpdatePreset)
                val latestOnDragPlacementChanged by rememberUpdatedState(onDragPlacementChanged)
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
                                    selectedControl = latestSelectedControl,
                                    canvasWidthPx = latestWidthPx,
                                    canvasHeightPx = latestHeightPx,
                                    effectiveScaleMultiplier = latestCanvasScale,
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
                                                effectiveScaleMultiplier = latestCanvasScale,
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
                                latestOnSelectControl(hit.type)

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
                                latestOnDragPlacementChanged(hit)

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
                                                    effectiveScaleMultiplier = latestCanvasScale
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
                                                        effectiveScaleMultiplier = latestCanvasScale
                                                    )
                                                )
                                            }
                                            currentPlacements = moved
                                            moved[hit.type]?.let { latestOnDragPlacementChanged(it) }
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
                                        latestOnTapControlToInspect(hit.type)
                                    }
                                    groupDragPlacements = emptyMap()
                                    latestOnDragPlacementChanged(null)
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
                                color = zoneColor.copy(alpha = 0.055f),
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
                        val stepPx = GridSnapper.GRID_STEP_DP.dp.toPx() * canvasScale
                        if (stepPx > 0f) {
                            val lineAlpha = if (preset.controls.isEmpty()) 0f else 0.14f
                            val strokePx = 0.75.dp.toPx()
                            var x = 0f
                            while (x <= size.width / 2f + 0.5f) {
                                drawLine(
                                    color = gridColor.copy(alpha = lineAlpha),
                                    start = Offset(x, 0f),
                                    end = Offset(x, size.height),
                                    strokeWidth = strokePx
                                )
                                x += stepPx
                            }
                            var rightX = size.width
                            while (rightX >= size.width / 2f - 0.5f) {
                                drawLine(
                                    color = gridColor.copy(alpha = lineAlpha),
                                    start = Offset(rightX, 0f),
                                    end = Offset(rightX, size.height),
                                    strokeWidth = strokePx
                                )
                                rightX -= stepPx
                            }
                            var y = size.height
                            while (y >= -0.5f) {
                                drawLine(
                                    color = gridColor.copy(alpha = lineAlpha),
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
                                scaleMultiplier = canvasScale
                            )
                            val cx = bounds.centerX
                            val cy = bounds.centerY
                            drawLine(
                                color = gridColor.copy(alpha = 0.42f),
                                start = Offset(cx, 0f),
                                end = Offset(cx, size.height),
                                strokeWidth = 1.dp.toPx()
                            )
                            drawLine(
                                color = gridColor.copy(alpha = 0.42f),
                                start = Offset(0f, cy),
                                end = Offset(size.width, cy),
                                strokeWidth = 1.dp.toPx()
                            )
                            drawCircle(
                                color = gridColor.copy(alpha = 0.85f),
                                radius = 3.5.dp.toPx(),
                                center = Offset(cx, cy)
                            )
                        }
                    }

                    if (preset.leftMoveZoneEnabled) {
                        Text(
                            text = "MOVE ZONE",
                            style = MaterialTheme.typography.labelSmall,
                            color = leftZoneColor.copy(alpha = 0.55f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    if (preset.fpsRightZoneEnabled) {
                        Text(
                            text = "LOOK ZONE",
                            style = MaterialTheme.typography.labelSmall,
                            color = zoneColor.copy(alpha = 0.55f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    val renderedControls = preset.controls.mapNotNull { placement ->
                        if (placement.visible || placement.type == selectedControl) {
                            val rendered = activeDragPlacement?.takeIf { it.type == placement.type }
                                ?: groupDragPlacements[placement.type]
                                ?: placement
                            rendered to rendered.resolveBoundsPx(
                                canvasWidthPx = widthPx,
                                canvasHeightPx = heightPx,
                                density = density.density,
                                scaleMultiplier = canvasScale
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
                                isSelectedInEditor = selectedControl == rendered.type ||
                                    rendered.type in selectedGroup,
                                renderScale = canvasScale,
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
                                        scaleMultiplier = canvasScale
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
                                    color = gridColor.copy(alpha = 0.7f),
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
            }
        }
    }
}
