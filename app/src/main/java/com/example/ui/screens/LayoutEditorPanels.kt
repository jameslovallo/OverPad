package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SwipeLeft
import androidx.compose.material.icons.filled.SwipeRight
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.rounded.AdsClick
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ButtonShape
import com.example.model.ControlIcon
import com.example.model.ControlPlacement
import com.example.model.ControlType
import com.example.model.ControllerPreset
import com.example.model.GridSnapper
import com.example.model.PresetCategory
import com.example.model.SPRINT_BUTTON_CONTROLS
import com.example.model.adsButtonOptionsFor
import com.example.model.controlIconPair
import com.example.model.toggleControlIconSelection
import com.example.ui.gamepad.ControlIconGlyph
import com.example.ui.gamepad.ControlIconPairGlyph
import com.example.ui.gamepad.GamepadControlIcon
import com.example.ui.gamepad.hasCustomIcon
import com.example.ui.theme.GamepadButtonFontFamily
import com.example.xinput.TouchMouseLookFilter
import kotlin.math.roundToInt

internal enum class EditorSection(
    val label: String,
    val icon: ImageVector
) {
    BUTTONS("Buttons", Icons.Default.Gamepad),
    STICKS("Sticks", Icons.Default.TouchApp),
    CANVAS("Canvas", Icons.Default.GridOn)
}

internal fun sectionForControl(control: ControlType): EditorSection =
    if (control == ControlType.LEFT_STICK || control == ControlType.RIGHT_STICK) {
        EditorSection.STICKS
    } else {
        EditorSection.BUTTONS
    }

@Composable
internal fun ExpressiveSectionBar(
    selected: EditorSection,
    onSelect: (EditorSection) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            EditorSection.entries.forEachIndexed { index, section ->
                val isSelected = section == selected
                val isFirst = index == 0
                val isLast = index == EditorSection.entries.lastIndex

                val cornerStart by animateDpAsState(
                    targetValue = if (isSelected || isFirst) 24.dp else 10.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "seg_start_${section.name}"
                )
                val cornerEnd by animateDpAsState(
                    targetValue = if (isSelected || isLast) 24.dp else 10.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "seg_end_${section.name}"
                )
                val containerColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        Color.Transparent
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "seg_bg_${section.name}"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "seg_fg_${section.name}"
                )

                val itemShape = RoundedCornerShape(
                    topStart = cornerStart,
                    bottomStart = cornerStart,
                    topEnd = cornerEnd,
                    bottomEnd = cornerEnd
                )

                Surface(
                    shape = itemShape,
                    color = containerColor,
                    contentColor = contentColor,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(itemShape)
                        .clickable { onSelect(section) }
                        .testTag("editor_section_${section.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = section.icon,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = section.label,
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
internal fun ControlInspectorPanel(
    preset: ControllerPreset,
    selectedControl: ControlType,
    selectedPlacement: ControlPlacement,
    onUpdatePreset: (ControllerPreset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Calm Hero Identity Card for the tapped control
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ControlGlyphBadge(
                        controlType = selectedControl,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = selectedControl.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = selectedControl.xinputBinding,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (selectedControl.canHide) {
                    Spacer(Modifier.width(10.dp))
                    val visible = selectedPlacement.visible
                    val pillBg by animateColorAsState(
                        targetValue = if (visible) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "visibility_pill_bg"
                    )
                    val pillFg by animateColorAsState(
                        targetValue = if (visible) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "visibility_pill_fg"
                    )
                    Surface(
                        onClick = {
                            onUpdatePreset(
                                preset.updatePlacement(selectedPlacement.copy(visible = !visible))
                            )
                        },
                        shape = RoundedCornerShape(50),
                        color = pillBg,
                        contentColor = pillFg,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("control_visibility_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (visible) "Shown" else "Hidden",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        // Grouped Control Customization Cards
        val hasTriggerAimControls = selectedControl.supportsDragAim
        val isLeftStick = selectedControl == ControlType.LEFT_STICK
        val isDpad = selectedControl == ControlType.DPAD
        val showAdsButtonOption = selectedControl != ControlType.SETTINGS
        val showIconOption = !isDpad
        val adsOptions = remember(selectedControl) { adsButtonOptionsFor(selectedControl) }
        ExpressiveGroupedStack {
            item(
                isFirst = true,
                isLast = !selectedControl.supportsShape &&
                    !selectedControl.supportsToggle &&
                    !hasTriggerAimControls &&
                    !isLeftStick &&
                    !showAdsButtonOption &&
                    !showIconOption &&
                    !isDpad
            ) {
                ExpressiveSliderItem(
                    icon = Icons.Default.AspectRatio,
                    title = "Control Size",
                    valueText = "${(selectedPlacement.scale * 100).roundToInt()}%",
                    value = selectedPlacement.scale,
                    valueRange = GridSnapper.MIN_SCALE..GridSnapper.MAX_SCALE,
                    onValueChange = { raw ->
                        onUpdatePreset(
                            preset.updatePlacement(selectedPlacement.copy(scale = GridSnapper.snapScale(raw)))
                        )
                    },
                    sliderTag = "control_size_slider"
                )
            }

            if (isLeftStick) {
                item(isFirst = false, isLast = !showAdsButtonOption && !showIconOption && !isDpad) {
                    SprintButtonDropdown(
                        preset = preset,
                        onUpdatePreset = onUpdatePreset
                    )
                }
            }

            if (selectedControl.supportsShape) {
                item(
                    isFirst = false,
                    isLast = !selectedControl.supportsToggle &&
                        !hasTriggerAimControls &&
                        !showAdsButtonOption &&
                        !showIconOption &&
                        !isDpad
                ) {
                    val currentShape = selectedPlacement.resolvedShape()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Button Shape",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ButtonShape.entries.forEachIndexed { index, shapeOption ->
                                val isSelected = currentShape == shapeOption
                                val isFirst = index == 0
                                val isLast = index == ButtonShape.entries.lastIndex
                                val startCorner by animateDpAsState(
                                    targetValue = if (isSelected || isFirst) 20.dp else 8.dp,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "shape_start_${shapeOption.name}"
                                )
                                val endCorner by animateDpAsState(
                                    targetValue = if (isSelected || isLast) 20.dp else 8.dp,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "shape_end_${shapeOption.name}"
                                )
                                val bg by animateColorAsState(
                                    targetValue = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "shape_bg_${shapeOption.name}"
                                )
                                val fg by animateColorAsState(
                                    targetValue = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "shape_fg_${shapeOption.name}"
                                )
                                val pillShape = RoundedCornerShape(
                                    topStart = startCorner,
                                    bottomStart = startCorner,
                                    topEnd = endCorner,
                                    bottomEnd = endCorner
                                )

                                Surface(
                                    shape = pillShape,
                                    color = bg,
                                    contentColor = fg,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 52.dp)
                                        .clip(pillShape)
                                        .clickable {
                                            onUpdatePreset(
                                                preset.updatePlacement(selectedPlacement.copy(shape = shapeOption))
                                            )
                                        }
                                        .testTag("shape_chip_${shapeOption.name.lowercase()}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)
                                    ) {
                                        ShapeGlyphPreview(
                                            shape = shapeOption,
                                            color = fg
                                        )
                                        Text(
                                            text = shapeOption.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showIconOption) {
                item(
                    isFirst = false,
                    isLast = !selectedControl.supportsToggle && !hasTriggerAimControls && !showAdsButtonOption
                ) {
                    IconPickerRow(
                        title = "Control Icon",
                        subtitle = "Swipe the row. Tap up to two icons to show them with a slash.",
                        selected = controlIconPair(selectedPlacement.icon, selectedPlacement.icon2),
                        onSelect = { icons ->
                            onUpdatePreset(
                                preset.updatePlacement(
                                    selectedPlacement.copy(
                                        icon = icons.getOrNull(0),
                                        icon2 = icons.getOrNull(1)
                                    )
                                )
                            )
                        },
                        tagPrefix = "control_icon"
                    )
                }
            }

            if (isDpad) {
                item(
                    isFirst = false,
                    isLast = !selectedControl.supportsToggle && !hasTriggerAimControls && !showAdsButtonOption
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                        IconPickerRow(
                            title = "Up Arrow Icon",
                            selected = controlIconPair(selectedPlacement.dpadUpIcon, selectedPlacement.dpadUpIcon2),
                            onSelect = { icons ->
                                onUpdatePreset(
                                    preset.updatePlacement(
                                        selectedPlacement.copy(
                                            dpadUpIcon = icons.getOrNull(0),
                                            dpadUpIcon2 = icons.getOrNull(1)
                                        )
                                    )
                                )
                            },
                            tagPrefix = "dpad_up_icon",
                            compact = true
                        )
                        IconPickerRow(
                            title = "Down Arrow Icon",
                            selected = controlIconPair(selectedPlacement.dpadDownIcon, selectedPlacement.dpadDownIcon2),
                            onSelect = { icons ->
                                onUpdatePreset(
                                    preset.updatePlacement(
                                        selectedPlacement.copy(
                                            dpadDownIcon = icons.getOrNull(0),
                                            dpadDownIcon2 = icons.getOrNull(1)
                                        )
                                    )
                                )
                            },
                            tagPrefix = "dpad_down_icon",
                            compact = true
                        )
                        IconPickerRow(
                            title = "Left Arrow Icon",
                            selected = controlIconPair(selectedPlacement.dpadLeftIcon, selectedPlacement.dpadLeftIcon2),
                            onSelect = { icons ->
                                onUpdatePreset(
                                    preset.updatePlacement(
                                        selectedPlacement.copy(
                                            dpadLeftIcon = icons.getOrNull(0),
                                            dpadLeftIcon2 = icons.getOrNull(1)
                                        )
                                    )
                                )
                            },
                            tagPrefix = "dpad_left_icon",
                            compact = true
                        )
                        IconPickerRow(
                            title = "Right Arrow Icon",
                            selected = controlIconPair(selectedPlacement.dpadRightIcon, selectedPlacement.dpadRightIcon2),
                            onSelect = { icons ->
                                onUpdatePreset(
                                    preset.updatePlacement(
                                        selectedPlacement.copy(
                                            dpadRightIcon = icons.getOrNull(0),
                                            dpadRightIcon2 = icons.getOrNull(1)
                                        )
                                    )
                                )
                            },
                            tagPrefix = "dpad_right_icon",
                            compact = true
                        )
                    }
                }
            }

            if (selectedControl.supportsToggle) {
                item(isFirst = false, isLast = !hasTriggerAimControls && !showAdsButtonOption) {
                    ExpressiveSwitchItem(
                        icon = Icons.Rounded.CenterFocusStrong,
                        title = "Toggle Mode",
                        subtitle = "Tap once to hold active until tapped again",
                        checked = selectedPlacement.toggleable,
                        onCheckedChange = { enabled ->
                            onUpdatePreset(
                                preset.updatePlacement(selectedPlacement.copy(toggleable = enabled))
                            )
                        },
                        switchTag = "control_toggle_switch"
                    )
                }
            }

            if (showAdsButtonOption) {
                item(isFirst = false, isLast = !hasTriggerAimControls) {
                    ButtonPickerDropdown(
                        title = "Bind Control",
                        subtitle = "Press or steer this control while ${selectedControl.displayName} is held. Drag away to steer a bound thumbstick.",
                        selected = selectedPlacement.adsButton,
                        options = adsOptions,
                        onSelect = { button ->
                            onUpdatePreset(
                                preset.updatePlacement(
                                    selectedPlacement.copy(adsButton = button)
                                )
                            )
                        },
                        tagPrefix = "trigger_ads_button"
                    )
                }
            }

            if (hasTriggerAimControls) {
                item(isFirst = false, isLast = true) {
                    ExpressiveSwitchItem(
                        icon = Icons.Rounded.AdsClick,
                        title = "Trigger Swipe Look (LT / RT)",
                        subtitle = "Swipe while holding this trigger to track targets",
                        checked = preset.triggerDragAimEnabled,
                        onCheckedChange = { enabled ->
                            onUpdatePreset(preset.copy(triggerDragAimEnabled = enabled))
                        },
                        switchTag = "trigger_drag_aim_switch"
                    )
                }
            }
        }
    }
}

@Composable
internal fun ButtonsPanel(
    preset: ControllerPreset,
    selectedControl: ControlType,
    onSelectControl: (ControlType) -> Unit,
    onUpdatePreset: (ControllerPreset) -> Unit
) {
    val buttonControls = remember {
        ControlType.entries.filter { it != ControlType.LEFT_STICK && it != ControlType.RIGHT_STICK }
    }
    val activeButton = selectedControl.takeIf { it in buttonControls }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ControlSelectorRow(
            controls = buttonControls,
            selected = activeButton,
            onSelect = onSelectControl
        )
        if (activeButton != null) {
            ControlInspectorPanel(
                preset = preset,
                selectedControl = activeButton,
                selectedPlacement = preset.placementFor(activeButton),
                onUpdatePreset = onUpdatePreset
            )
        }
    }
}

@Composable
private fun ControlSelectorRow(
    controls: List<ControlType>,
    selected: ControlType?,
    onSelect: (ControlType) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        controls.forEach { control ->
            val isSelected = control == selected
            Surface(
                onClick = { onSelect(control) },
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                contentColor = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("editor_control_chip_${control.name.lowercase()}")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ControlGlyphBadge(
                        controlType = control,
                        containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        badgeSize = 28.dp,
                        iconSize = 16.dp
                    )
                    Text(
                        text = control.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun SticksPanel(
    preset: ControllerPreset,
    antiDeadzone: Float,
    onUpdateAntiDeadzone: (Float) -> Unit,
    onUpdatePreset: (ControllerPreset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ExpressiveSectionGroupHeader(title = "Left Stick")
        ControlInspectorPanel(
            preset = preset,
            selectedControl = ControlType.LEFT_STICK,
            selectedPlacement = preset.placementFor(ControlType.LEFT_STICK),
            onUpdatePreset = onUpdatePreset
        )
        Spacer(Modifier.height(4.dp))
        ExpressiveSectionGroupHeader(title = "Left Touch Zone")
        ExpressiveGroupedStack {
            item(isFirst = true, isLast = true) {
                ExpressiveSwitchItem(
                    icon = Icons.Default.SwipeLeft,
                    title = "Left-Half Screen Move",
                    subtitle = "Touch anywhere on the left half to move",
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
        }
        Spacer(Modifier.height(4.dp))
        ExpressiveSectionGroupHeader(title = "Right Stick")
        ControlInspectorPanel(
            preset = preset,
            selectedControl = ControlType.RIGHT_STICK,
            selectedPlacement = preset.placementFor(ControlType.RIGHT_STICK),
            onUpdatePreset = onUpdatePreset
        )
        Spacer(Modifier.height(4.dp))
        ExpressiveSectionGroupHeader(title = "Right Touch Zone")
        ExpressiveGroupedStack {
            item(isFirst = true, isLast = true) {
                ExpressiveSwitchItem(
                    icon = Icons.Default.SwipeRight,
                    title = "Right-Half Screen Look",
                    subtitle = "Swipe anywhere on the right half to aim",
                    checked = preset.fpsRightZoneEnabled,
                    onCheckedChange = { onUpdatePreset(preset.copy(fpsRightZoneEnabled = it)) }
                )
            }
        }
        AimControlPanel(
            preset = preset,
            antiDeadzone = antiDeadzone,
            onUpdateAntiDeadzone = onUpdateAntiDeadzone,
            onUpdatePreset = onUpdatePreset
        )
    }
}

@Composable
internal fun CanvasPanel(
    preset: ControllerPreset,
    previewCols: Int,
    onUpdatePreset: (ControllerPreset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ExpressiveSectionGroupHeader(title = "Canvas")
        CanvasSettingsPanel(
            preset = preset,
            previewCols = previewCols,
            onUpdatePreset = onUpdatePreset
        )
    }
}

@Composable
private fun SprintButtonDropdown(
    preset: ControllerPreset,
    onUpdatePreset: (ControllerPreset) -> Unit
) {
    ButtonPickerDropdown(
        title = "Sprint button",
        subtitle = "Hold left stick fully forward for 1.5 seconds to hold this button. Release the stick or pull backward to release it.",
        selected = preset.sprintButton,
        options = SPRINT_BUTTON_CONTROLS,
        onSelect = { button ->
            onUpdatePreset(preset.copy(sprintButton = button))
        },
        tagPrefix = "sprint_button",
        contentDescription = "Select sprint button"
    )
}

@Composable
private fun ButtonPickerDropdown(
    title: String,
    subtitle: String,
    selected: ControlType?,
    options: List<ControlType>,
    onSelect: (ControlType?) -> Unit,
    tagPrefix: String,
    contentDescription: String = "Select button"
) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = { expanded = true },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("${tagPrefix}_dropdown")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = selected?.displayName ?: "None",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = contentDescription,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("None") },
                    onClick = {
                        expanded = false
                        onSelect(null)
                    },
                    modifier = Modifier.testTag("${tagPrefix}_option_none")
                )
                options.forEach { control ->
                    DropdownMenuItem(
                        text = { Text(control.displayName) },
                        onClick = {
                            expanded = false
                            onSelect(control)
                        },
                        modifier = Modifier.testTag(
                            "${tagPrefix}_option_${control.name.lowercase()}"
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun IconPickerRow(
    title: String,
    selected: List<ControlIcon>,
    onSelect: (List<ControlIcon>) -> Unit,
    tagPrefix: String,
    subtitle: String? = null,
    compact: Boolean = false
) {
    val options = remember { ControlIcon.alphabeticalOptions() }
    val rowScroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (selected.isNotEmpty()) {
                ControlIconPairGlyph(
                    icons = selected,
                    tint = MaterialTheme.colorScheme.onSurface,
                    size = 20.dp
                )
                Text(
                    text = selected.joinToString(" / ") { it.displayName },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Clear",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelect(emptyList()) }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("${tagPrefix}_clear")
                )
            } else {
                Text(
                    text = "None",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rowScroll)
                .testTag("${tagPrefix}_row"),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { iconOption ->
                val isSelected = iconOption in selected
                Surface(
                    onClick = { onSelect(toggleControlIconSelection(selected, iconOption)) },
                    shape = RoundedCornerShape(12.dp),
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
                        .heightIn(min = 56.dp)
                        .testTag("${tagPrefix}_option_${iconOption.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ControlIconGlyph(
                            icon = iconOption,
                            tint = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            size = 22.dp
                        )
                        Text(
                            text = iconOption.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 76.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CanvasSettingsPanel(
    preset: ControllerPreset,
    previewCols: Int,
    onUpdatePreset: (ControllerPreset) -> Unit
) {
    ExpressiveGroupedStack {
        item(isFirst = true, isLast = false) {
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
                sliderTag = "preset_opacity_slider"
            )
        }

        item(isFirst = false, isLast = false) {
            ExpressiveSwitchItem(
                icon = Icons.Default.GridOn,
                title = "Snap to Grid",
                subtitle = "Align dragged controls cleanly to grid lines",
                checked = preset.snapToGrid,
                onCheckedChange = { onUpdatePreset(preset.copy(snapToGrid = it)) }
            )
        }

        item(isFirst = false, isLast = true) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Grid Divisions",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Controls placement density across the screen",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ValueBadge(text = "${preset.gridRows} × $previewCols")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            val nextRows = (preset.gridRows - 1).coerceIn(
                                GridSnapper.MIN_GRID_ROWS,
                                GridSnapper.MAX_GRID_ROWS
                            )
                            onUpdatePreset(preset.copy(gridRows = nextRows))
                        },
                        enabled = preset.gridRows > GridSnapper.MIN_GRID_ROWS,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("grid_rows_decrease_button")
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Decrease vertical grid divisions")
                    }

                    Slider(
                        value = preset.gridRows.toFloat(),
                        onValueChange = { raw ->
                            val nextRows = raw.roundToInt().coerceIn(
                                GridSnapper.MIN_GRID_ROWS,
                                GridSnapper.MAX_GRID_ROWS
                            )
                            onUpdatePreset(preset.copy(gridRows = nextRows))
                        },
                        valueRange = GridSnapper.MIN_GRID_ROWS.toFloat()..GridSnapper.MAX_GRID_ROWS.toFloat(),
                        steps = GridSnapper.MAX_GRID_ROWS - GridSnapper.MIN_GRID_ROWS - 1,
                        colors = cleanExpressiveSliderColors(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("grid_rows_slider")
                    )

                    FilledTonalIconButton(
                        onClick = {
                            val nextRows = (preset.gridRows + 1).coerceIn(
                                GridSnapper.MIN_GRID_ROWS,
                                GridSnapper.MAX_GRID_ROWS
                            )
                            onUpdatePreset(preset.copy(gridRows = nextRows))
                        },
                        enabled = preset.gridRows < GridSnapper.MAX_GRID_ROWS,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("grid_rows_increase_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Increase vertical grid divisions")
                    }
                }
            }
        }
    }
}

@Composable
private fun AimControlPanel(
    preset: ControllerPreset,
    antiDeadzone: Float,
    onUpdateAntiDeadzone: (Float) -> Unit,
    onUpdatePreset: (ControllerPreset) -> Unit
) {
    val showAimTuning = preset.fpsRightZoneEnabled ||
        preset.triggerDragAimEnabled ||
        preset.category == PresetCategory.FPS

    AnimatedVisibility(
        visible = showAimTuning,
        enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
            expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
        exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
            shrinkVertically(spring(stiffness = Spring.StiffnessMedium))
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Spacer(Modifier.height(4.dp))
            ExpressiveSectionGroupHeader(title = "Aim Control")

            val clampedSensitivity = TouchMouseLookFilter.snapSensitivity(preset.fpsLookSensitivity)
            ExpressiveGroupedStack {
                item(isFirst = true, isLast = false) {
                    ExpressiveSliderItem(
                        icon = Icons.Default.Tune,
                        title = "Look Sensitivity",
                        subtitle = "Perceptual 1–10 look speed (5 default)",
                        valueText = TouchMouseLookFilter.formatSensitivityLabel(clampedSensitivity),
                        value = clampedSensitivity,
                        valueRange = TouchMouseLookFilter.MIN_SENSITIVITY..TouchMouseLookFilter.MAX_SENSITIVITY,
                        steps = TouchMouseLookFilter.SENSITIVITY_STEPS,
                        onValueChange = { raw ->
                            onUpdatePreset(
                                preset.copy(fpsLookSensitivity = TouchMouseLookFilter.snapSensitivity(raw))
                            )
                        },
                        sliderTag = "look_sensitivity_slider"
                    )
                }

                item(isFirst = false, isLast = false) {
                    ExpressiveSliderItem(
                        icon = Icons.Rounded.CenterFocusStrong,
                        title = "Deadzone Boost",
                        subtitle = "Overcomes game stick deadzones on micro-aim",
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
                        sliderTag = "deadzone_boost_slider"
                    )
                }

                item(isFirst = false, isLast = true) {
                    ExpressiveSwitchItem(
                        icon = Icons.Rounded.SwapVert,
                        title = "Invert Right Y",
                        subtitle = "Flip vertical camera look direction",
                        checked = preset.invertRightY,
                        onCheckedChange = { onUpdatePreset(preset.copy(invertRightY = it)) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HiddenControlsBottomSheet(
    hiddenControls: List<ControlPlacement>,
    onShowControl: (ControlType) -> Unit,
    onInspectGhostControl: (ControlType) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Hidden Controls",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Restore a control to show it on the overlay, or tap a row to inspect it on the canvas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                hiddenControls.forEachIndexed { index, placement ->
                    val isFirst = index == 0
                    val isLast = index == hiddenControls.lastIndex
                    val topCorner = if (isFirst) 20.dp else 8.dp
                    val bottomCorner = if (isLast) 20.dp else 8.dp
                    val rowShape = RoundedCornerShape(
                        topStart = topCorner,
                        topEnd = topCorner,
                        bottomStart = bottomCorner,
                        bottomEnd = bottomCorner
                    )

                    Surface(
                        shape = rowShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .clickable { onInspectGhostControl(placement.type) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ControlGlyphBadge(
                                    controlType = placement.type,
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Column {
                                    Text(
                                        text = placement.type.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = placement.type.xinputBinding,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            FilledTonalButton(
                                onClick = { onShowControl(placement.type) },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Visibility,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Show")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ControlGlyphBadge(
    controlType: ControlType,
    containerColor: Color,
    contentColor: Color,
    badgeSize: androidx.compose.ui.unit.Dp = 44.dp,
    iconSize: androidx.compose.ui.unit.Dp = 22.dp
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        modifier = Modifier.size(badgeSize)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (controlType.hasCustomIcon()) {
                GamepadControlIcon(
                    controlType = controlType,
                    tint = contentColor,
                    size = iconSize
                )
            } else {
                Text(
                    text = controlType.shortLabel,
                    fontFamily = GamepadButtonFontFamily,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun ShapeGlyphPreview(
    shape: ButtonShape,
    color: Color
) {
    Canvas(modifier = Modifier.size(width = 24.dp, height = 16.dp)) {
        val stroke = Stroke(width = 1.8.dp.toPx())
        when (shape) {
            ButtonShape.CIRCLE -> {
                val r = (minOf(size.width, size.height) - stroke.width) / 2f
                drawCircle(color = color, radius = r, style = stroke)
            }
            ButtonShape.ROUNDED -> {
                val side = minOf(size.width, size.height) - stroke.width
                val left = (size.width - side) / 2f
                val top = (size.height - side) / 2f
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, top),
                    size = Size(side, side),
                    cornerRadius = CornerRadius(side * 0.28f, side * 0.28f),
                    style = stroke
                )
            }
            ButtonShape.PILL -> {
                val h = size.height - stroke.width
                val w = size.width - stroke.width
                drawRoundRect(
                    color = color,
                    topLeft = Offset(stroke.width / 2f, stroke.width / 2f),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(h / 2f, h / 2f),
                    style = stroke
                )
            }
            ButtonShape.SQUARE -> {
                val side = minOf(size.width, size.height) - stroke.width
                val left = (size.width - side) / 2f
                val top = (size.height - side) / 2f
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, top),
                    size = Size(side, side),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    style = stroke
                )
            }
        }
    }
}

@Composable
fun ExpressiveSectionGroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 6.dp)
    )
}

class ExpressiveStackScope {
    val items = mutableListOf<Triple<Boolean, Boolean, @Composable () -> Unit>>()

    fun item(
        isFirst: Boolean,
        isLast: Boolean,
        content: @Composable () -> Unit
    ) {
        items.add(Triple(isFirst, isLast, content))
    }
}

@Composable
fun ExpressiveGroupedStack(
    content: ExpressiveStackScope.() -> Unit
) {
    val scope = ExpressiveStackScope().apply(content)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        scope.items.forEach { (isFirst, isLast, itemContent) ->
            val topCorner = if (isFirst) 24.dp else 8.dp
            val bottomCorner = if (isLast) 24.dp else 8.dp
            Surface(
                shape = RoundedCornerShape(
                    topStart = topCorner,
                    topEnd = topCorner,
                    bottomStart = bottomCorner,
                    bottomEnd = bottomCorner
                ),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                itemContent()
            }
        }
    }
}

@Composable
fun ExpressiveSliderItem(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
    sliderTag: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LeadingOptionIcon(icon = icon)
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            ValueBadge(text = valueText)
        }

        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            colors = cleanExpressiveSliderColors(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(sliderTag)
        )
    }
}

@Composable
fun ExpressiveSwitchItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LeadingOptionIcon(
                icon = icon,
                highlighted = checked
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (switchTag != null) Modifier.testTag(switchTag) else Modifier
        )
    }
}

@Composable
private fun LeadingOptionIcon(
    icon: ImageVector,
    highlighted: Boolean = false
) {
    val bg by animateColorAsState(
        targetValue = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "opt_icon_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (highlighted) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "opt_icon_fg"
    )
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
fun ValueBadge(text: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.20f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun cleanExpressiveSliderColors() = SliderDefaults.colors(
    activeTickColor = Color.Transparent,
    inactiveTickColor = Color.Transparent,
    disabledActiveTickColor = Color.Transparent,
    disabledInactiveTickColor = Color.Transparent
)
