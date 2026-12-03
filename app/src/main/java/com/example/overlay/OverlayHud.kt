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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.SwipeLeft
import androidx.compose.material.icons.filled.SwipeRight
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.rounded.AdsClick
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.OverlayRuntimeState
import com.example.model.ControlType
import com.example.model.ControllerPreset
import com.example.model.GridSnapper
import com.example.model.PresetCategory
import com.example.ui.screens.ExpressiveGroupedStack
import com.example.ui.screens.ExpressiveSectionGroupHeader
import com.example.ui.screens.ExpressiveSliderItem
import com.example.ui.screens.ExpressiveSwitchItem
import com.example.ui.theme.OverPadTheme
import com.example.xinput.TouchMouseLookFilter
import kotlin.math.roundToInt

private enum class HudTab(
    val label: String,
    val icon: ImageVector
) {
    PRESETS("Presets", Icons.Default.Gamepad),
    TOUCH_AIM("Touch & Aim", Icons.Default.Tune)
}

@Composable
fun OverlaySettingsHud(
    runtimeState: OverlayRuntimeState,
    allPresets: List<ControllerPreset>,
    antiDeadzone: Float = TouchMouseLookFilter.DEFAULT_ANTI_DEADZONE,
    onUpdateAntiDeadzone: (Float) -> Unit = {},
    onSelectPreset: (ControllerPreset) -> Unit,
    onBindForegroundApp: (String, String, String) -> Unit,
    onUpdatePreset: (ControllerPreset) -> Unit,
    onEnterEditMode: () -> Unit,
    onOpenMainApp: () -> Unit,
    onStopOverlay: () -> Unit,
    onDismiss: () -> Unit
) {
    OverPadTheme {
        val preset = runtimeState.activePreset
        var activeTab by rememberSaveable { mutableStateOf(HudTab.PRESETS) }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.54f))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .clickable(onClick = onDismiss)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val isWideLandscape = maxWidth >= 560.dp
            val modalMaxWidth = if (isWideLandscape) 720.dp else 460.dp
            val modalMaxHeight = (maxHeight * 0.92f).coerceIn(300.dp, if (isWideLandscape) 450.dp else 640.dp)

            Surface(
                modifier = Modifier
                    .widthIn(max = modalMaxWidth)
                    .fillMaxWidth()
                    .heightIn(max = modalMaxHeight)
                    .clickable(enabled = false) {},
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.97f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 8.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f))
            ) {
                if (isWideLandscape) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Left Rail: Brand, App Bind & Pinned Quick Actions
                        Column(
                            modifier = Modifier
                                .width(224.dp)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                HudBrandHeader(
                                    presetName = preset.name,
                                    detectedAppLabel = runtimeState.detectedAppLabel
                                )

                                if (!runtimeState.detectedPackageName.isNullOrBlank()) {
                                    HudAppBindCard(
                                        appLabel = runtimeState.detectedAppLabel
                                            ?: runtimeState.detectedPackageName,
                                        isBound = runtimeState.autoMatchedByApp,
                                        onBind = {
                                            onBindForegroundApp(
                                                runtimeState.detectedPackageName,
                                                runtimeState.detectedAppLabel
                                                    ?: runtimeState.detectedPackageName,
                                                preset.id
                                            )
                                        }
                                    )
                                }
                            }

                            HudActionCluster(
                                isWide = true,
                                onEnterEditMode = onEnterEditMode,
                                onOpenMainApp = onOpenMainApp,
                                onStopOverlay = onStopOverlay
                            )
                        }

                        // Right Workspace: Segmented Switcher + Scrollable Calm Content
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                HudTabSwitcher(
                                    selected = activeTab,
                                    onSelect = { activeTab = it },
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close HUD"
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                HudTabContent(
                                    tab = activeTab,
                                    preset = preset,
                                    allPresets = allPresets,
                                    antiDeadzone = antiDeadzone,
                                    onSelectPreset = onSelectPreset,
                                    onUpdatePreset = onUpdatePreset,
                                    onUpdateAntiDeadzone = onUpdateAntiDeadzone
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            HudBrandHeader(
                                presetName = preset.name,
                                detectedAppLabel = runtimeState.detectedAppLabel,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close HUD")
                            }
                        }

                        if (!runtimeState.detectedPackageName.isNullOrBlank()) {
                            HudAppBindCard(
                                appLabel = runtimeState.detectedAppLabel
                                    ?: runtimeState.detectedPackageName,
                                isBound = runtimeState.autoMatchedByApp,
                                onBind = {
                                    onBindForegroundApp(
                                        runtimeState.detectedPackageName,
                                        runtimeState.detectedAppLabel
                                            ?: runtimeState.detectedPackageName,
                                        preset.id
                                    )
                                }
                            )
                        }

                        HudTabSwitcher(
                            selected = activeTab,
                            onSelect = { activeTab = it },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        ) {
                            HudTabContent(
                                tab = activeTab,
                                preset = preset,
                                allPresets = allPresets,
                                antiDeadzone = antiDeadzone,
                                onSelectPreset = onSelectPreset,
                                onUpdatePreset = onUpdatePreset,
                                onUpdateAntiDeadzone = onUpdateAntiDeadzone
                            )
                        }

                        HudActionCluster(
                            isWide = false,
                            onEnterEditMode = onEnterEditMode,
                            onOpenMainApp = onOpenMainApp,
                            onStopOverlay = onStopOverlay
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HudBrandHeader(
    presetName: String,
    detectedAppLabel: String?,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "OverPad",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = detectedAppLabel ?: presetName,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HudAppBindCard(
    appLabel: String,
    isBound: Boolean,
    onBind: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    Icons.Default.Apps,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = appLabel,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(6.dp))
            FilledTonalButton(
                onClick = onBind,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (isBound) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = if (isBound) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    }
                ),
                modifier = Modifier.height(34.dp)
            ) {
                if (isBound) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = if (isBound) "Bound" else "Bind",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun HudTabSwitcher(
    selected: HudTab,
    onSelect: (HudTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            HudTab.entries.forEachIndexed { index, tab ->
                val isSelected = tab == selected
                val isFirst = index == 0
                val isLast = index == HudTab.entries.lastIndex

                val cornerStart by animateDpAsState(
                    targetValue = if (isSelected || isFirst) 22.dp else 10.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "hud_tab_start_${tab.name}"
                )
                val cornerEnd by animateDpAsState(
                    targetValue = if (isSelected || isLast) 22.dp else 10.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "hud_tab_end_${tab.name}"
                )
                val bg by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        Color.Transparent
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "hud_tab_bg_${tab.name}"
                )
                val fg by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "hud_tab_fg_${tab.name}"
                )

                val itemShape = RoundedCornerShape(
                    topStart = cornerStart,
                    bottomStart = cornerStart,
                    topEnd = cornerEnd,
                    bottomEnd = cornerEnd
                )

                Surface(
                    shape = itemShape,
                    color = bg,
                    contentColor = fg,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(itemShape)
                        .clickable { onSelect(tab) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HudTabContent(
    tab: HudTab,
    preset: ControllerPreset,
    allPresets: List<ControllerPreset>,
    antiDeadzone: Float,
    onSelectPreset: (ControllerPreset) -> Unit,
    onUpdatePreset: (ControllerPreset) -> Unit,
    onUpdateAntiDeadzone: (Float) -> Unit
) {
    AnimatedContent(
        targetState = tab,
        transitionSpec = {
            fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) togetherWith
                fadeOut(spring(stiffness = Spring.StiffnessMedium))
        },
        label = "hud_tab_content"
    ) { current ->
        when (current) {
            HudTab.PRESETS -> {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        allPresets.forEachIndexed { index, item ->
                            val selected = item.id == preset.id
                            val isFirst = index == 0
                            val isLast = index == allPresets.lastIndex
                            val topCorner = if (isFirst) 22.dp else 8.dp
                            val bottomCorner = if (isLast) 22.dp else 8.dp
                            val itemShape = RoundedCornerShape(
                                topStart = topCorner,
                                topEnd = topCorner,
                                bottomStart = bottomCorner,
                                bottomEnd = bottomCorner
                            )
                            val bg by animateColorAsState(
                                targetValue = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "hud_preset_bg_${item.id}"
                            )
                            val fg by animateColorAsState(
                                targetValue = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "hud_preset_fg_${item.id}"
                            )

                            Surface(
                                shape = itemShape,
                                color = bg,
                                contentColor = fg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(itemShape)
                                    .clickable { onSelectPreset(item) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.category.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) {
                                                fg.copy(alpha = 0.78f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Active preset",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    ExpressiveGroupedStack {
                        item(isFirst = true, isLast = true) {
                            ExpressiveSliderItem(
                                icon = Icons.Default.Opacity,
                                title = "Overlay Opacity",
                                valueText = "${(preset.opacity * 100).roundToInt()}%",
                                value = preset.opacity,
                                valueRange = GridSnapper.MIN_OPACITY..GridSnapper.MAX_OPACITY,
                                steps = GridSnapper.OPACITY_STEPS,
                                onValueChange = { raw ->
                                    onUpdatePreset(preset.copy(opacity = GridSnapper.snapOpacity(raw)))
                                },
                                sliderTag = "hud_opacity_slider"
                            )
                        }
                    }
                }
            }

            HudTab.TOUCH_AIM -> {
                val showAimCalibration = preset.fpsRightZoneEnabled ||
                    preset.triggerDragAimEnabled ||
                    preset.category == PresetCategory.FPS

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ExpressiveGroupedStack {
                        item(isFirst = true, isLast = false) {
                            ExpressiveSwitchItem(
                                icon = Icons.Default.SwipeLeft,
                                title = "Left-Half Screen Move",
                                subtitle = "Touch left half to move",
                                checked = preset.leftMoveZoneEnabled,
                                onCheckedChange = { enabled ->
                                    val updatedControls = preset.controls.map {
                                        if (it.type == ControlType.LEFT_STICK) it.copy(visible = !enabled) else it
                                    }
                                    onUpdatePreset(
                                        preset.copy(
                                            leftMoveZoneEnabled = enabled,
                                            controls = updatedControls
                                        )
                                    )
                                }
                            )
                        }
                        item(isFirst = false, isLast = false) {
                            ExpressiveSwitchItem(
                                icon = Icons.Default.SwipeRight,
                                title = "Right-Half Screen Look",
                                subtitle = "Swipe right half to aim",
                                checked = preset.fpsRightZoneEnabled,
                                onCheckedChange = { onUpdatePreset(preset.copy(fpsRightZoneEnabled = it)) }
                            )
                        }
                        item(isFirst = false, isLast = true) {
                            ExpressiveSwitchItem(
                                icon = Icons.Rounded.AdsClick,
                                title = "Trigger Swipe Look (LT / RT)",
                                subtitle = "Swipe while holding triggers",
                                checked = preset.triggerDragAimEnabled,
                                onCheckedChange = { onUpdatePreset(preset.copy(triggerDragAimEnabled = it)) }
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showAimCalibration,
                        enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                            expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                            shrinkVertically(spring(stiffness = Spring.StiffnessMedium))
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExpressiveSectionGroupHeader(title = "Aim Calibration")
                            val clampedSensitivity = preset.fpsLookSensitivity.coerceIn(
                                TouchMouseLookFilter.MIN_SENSITIVITY,
                                TouchMouseLookFilter.MAX_SENSITIVITY
                            )
                            ExpressiveGroupedStack {
                                item(isFirst = true, isLast = false) {
                                    ExpressiveSliderItem(
                                        icon = Icons.Default.Tune,
                                        title = "Look Sensitivity",
                                        valueText = "${"%.2f".format(clampedSensitivity)}×",
                                        value = clampedSensitivity,
                                        valueRange = TouchMouseLookFilter.MIN_SENSITIVITY..TouchMouseLookFilter.MAX_SENSITIVITY,
                                        steps = TouchMouseLookFilter.SENSITIVITY_STEPS,
                                        onValueChange = { raw ->
                                            onUpdatePreset(
                                                preset.copy(fpsLookSensitivity = TouchMouseLookFilter.snapSensitivity(raw))
                                            )
                                        },
                                        sliderTag = "hud_look_sensitivity_slider"
                                    )
                                }
                                item(isFirst = false, isLast = false) {
                                    ExpressiveSliderItem(
                                        icon = Icons.Rounded.CenterFocusStrong,
                                        title = "Deadzone Boost",
                                        valueText = "${(antiDeadzone * 100).roundToInt()}%",
                                        value = antiDeadzone.coerceIn(
                                            TouchMouseLookFilter.MIN_ANTI_DEADZONE,
                                            TouchMouseLookFilter.MAX_ANTI_DEADZONE
                                        ),
                                        valueRange = TouchMouseLookFilter.MIN_ANTI_DEADZONE..TouchMouseLookFilter.MAX_ANTI_DEADZONE,
                                        steps = TouchMouseLookFilter.ANTI_DEADZONE_STEPS,
                                        onValueChange = { raw ->
                                            onUpdateAntiDeadzone(TouchMouseLookFilter.snapAntiDeadzone(raw))
                                        },
                                        sliderTag = "hud_deadzone_boost_slider"
                                    )
                                }
                                item(isFirst = false, isLast = true) {
                                    ExpressiveSwitchItem(
                                        icon = Icons.Rounded.SwapVert,
                                        title = "Invert Right Y",
                                        subtitle = "Flip vertical look axis",
                                        checked = preset.invertRightY,
                                        onCheckedChange = { onUpdatePreset(preset.copy(invertRightY = it)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HudActionCluster(
    isWide: Boolean,
    onEnterEditMode: () -> Unit,
    onOpenMainApp: () -> Unit,
    onStopOverlay: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onEnterEditMode,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Icon(Icons.Default.GridOn, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Edit Layout")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = onOpenMainApp,
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("App", maxLines = 1)
            }

            FilledTonalButton(
                onClick = onStopOverlay,
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ),
                modifier = Modifier
                    .weight(if (isWide) 1.1f else 1.25f)
                    .heightIn(min = 48.dp)
            ) {
                Icon(
                    Icons.Default.PowerSettingsNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Stop", maxLines = 1)
            }
        }
    }
}
