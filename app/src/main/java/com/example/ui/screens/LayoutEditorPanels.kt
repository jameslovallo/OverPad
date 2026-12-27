package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SwipeLeft
import androidx.compose.material.icons.filled.SwipeRight
import androidx.compose.material.icons.filled.SwapHoriz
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
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ButtonShape
import com.example.model.ControlIcon
import com.example.model.ControlPlacement
import com.example.model.ControlType
import com.example.model.ControllerPreset
import com.example.model.ControllerTheme
import com.example.model.GridSnapper
import com.example.model.MAX_CONTROL_ICONS
import com.example.model.PresetCategory
import com.example.model.SPRINT_BUTTON_CONTROLS
import com.example.model.STICK_DOUBLE_TAP_BUTTONS
import com.example.model.StickDoubleTapMode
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
internal fun EditorBottomNav(
    selected: EditorSection,
    onSelect: (EditorSection) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationBar(modifier = modifier) {
        EditorSection.entries.forEach { section ->
            NavigationBarItem(
                selected = section == selected,
                onClick = { onSelect(section) },
                icon = {
                    Icon(
                        imageVector = section.icon,
                        contentDescription = null
                    )
                },
                label = {
                    Text(text = section.label)
                },
                modifier = Modifier.testTag("editor_section_${section.name.lowercase()}")
            )
        }
    }
}

@Composable
internal fun ControlInspectorPanel(
    preset: ControllerPreset,
    selectedControl: ControlType,
    selectedPlacement: ControlPlacement,
    onUpdatePreset: (ControllerPreset) -> Unit,
    singleCard: Boolean = false,
    separateBehaviorCard: Boolean = false,
    touchZoneTitle: String? = null,
    touchZoneChecked: Boolean = false,
    onTouchZoneChange: ((Boolean) -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = selectedControl.displayName,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (selectedControl.canHide) {
                Spacer(Modifier.width(10.dp))
                Switch(
                    checked = selectedPlacement.visible,
                    onCheckedChange = { visible ->
                        onUpdatePreset(
                            preset.updatePlacement(selectedPlacement.copy(visible = visible))
                        )
                    },
                    modifier = Modifier.testTag("control_visibility_toggle")
                )
            }
        }

        // Grouped Control Customization Cards
        val hasTriggerAimControls = selectedControl.supportsDragAim
        val isLeftStick = selectedControl == ControlType.LEFT_STICK
        val isDpad = selectedControl == ControlType.DPAD
        val isStick = selectedControl == ControlType.LEFT_STICK || selectedControl == ControlType.RIGHT_STICK
        val showAdsButtonOption = selectedControl != ControlType.SETTINGS
        val showIconOption = !isDpad
        val showDoubleTapOption = isStick
        val showDoubleTapMode = showDoubleTapOption && selectedPlacement.doubleTapButton != null
        val adsOptions = remember(selectedControl) { adsButtonOptionsFor(selectedControl) }
        val doubleTapOptions = remember { STICK_DOUBLE_TAP_BUTTONS }
        ExpressiveGroupedStack(singleCard = singleCard || separateBehaviorCard) {
            item(
                isFirst = true,
                isLast = !selectedControl.supportsShape &&
                    !selectedControl.supportsToggle &&
                    !hasTriggerAimControls &&
                    !isLeftStick &&
                    !showAdsButtonOption &&
                    !showIconOption &&
                    !isDpad &&
                    !showDoubleTapOption,
                cardLabel = if (separateBehaviorCard) "Appearance" else null
            ) {
                ExpressiveSliderItem(
                    title = "Size",
                    subtitle = "${GridSnapper.GRID_STEP_DP.roundToInt()} dp steps",
                    valueText = "${selectedPlacement.effectiveHeightDp().roundToInt()} dp",
                    value = GridSnapper.snapScale(selectedPlacement.scale),
                    valueRange = GridSnapper.MIN_SCALE..GridSnapper.MAX_SCALE,
                    steps = GridSnapper.SCALE_SLIDER_STEPS,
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
                            text = "Shape",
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
                        title = "Icon",
                        selected = controlIconPair(
                            selectedPlacement.icon,
                            selectedPlacement.icon2,
                            selectedPlacement.icon3,
                            selectedPlacement.icon4
                        ),
                        onSelect = { icons ->
                            onUpdatePreset(
                                preset.updatePlacement(
                                    selectedPlacement.copy(
                                        icon = icons.getOrNull(0),
                                        icon2 = icons.getOrNull(1),
                                        icon3 = icons.getOrNull(2),
                                        icon4 = icons.getOrNull(3)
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
                            title = "Up Arrow",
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
                            compact = true,
                            maxIcons = 2
                        )
                        IconPickerRow(
                            title = "Down Arrow",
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
                            compact = true,
                            maxIcons = 2
                        )
                        IconPickerRow(
                            title = "Left Arrow",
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
                            compact = true,
                            maxIcons = 2
                        )
                        IconPickerRow(
                            title = "Right Arrow",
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
                            compact = true,
                            maxIcons = 2
                        )
                    }
                }
            }

            if (selectedControl.supportsToggle) {
                item(
                    isFirst = false,
                    isLast = !hasTriggerAimControls && !showAdsButtonOption,
                    startsNewGroup = separateBehaviorCard,
                    cardLabel = if (separateBehaviorCard) "Behavior" else null
                ) {
                    ExpressiveSwitchItem(
                        title = "Toggle",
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
                item(
                    isFirst = false,
                    isLast = !hasTriggerAimControls && !showDoubleTapOption,
                    startsNewGroup = separateBehaviorCard && !selectedControl.supportsToggle,
                    cardLabel = if (separateBehaviorCard && !selectedControl.supportsToggle) {
                        "Behavior"
                    } else {
                        null
                    }
                ) {
                    ButtonPickerDropdown(
                        title = "Bind",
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

            if (showDoubleTapOption) {
                item(
                    isFirst = false,
                    isLast = !showDoubleTapMode && touchZoneTitle == null
                ) {
                    ButtonPickerDropdown(
                        title = "Double-tap button",
                        subtitle = when (selectedControl) {
                            ControlType.LEFT_STICK ->
                                "Press this button when the move area is double-tapped"
                            ControlType.RIGHT_STICK ->
                                "Press this button when the look area is double-tapped"
                            else -> "Press this button when the drag area is double-tapped"
                        },
                        selected = selectedPlacement.doubleTapButton,
                        options = doubleTapOptions,
                        onSelect = { button ->
                            onUpdatePreset(
                                preset.updatePlacement(
                                    selectedPlacement.copy(
                                        doubleTapButton = button,
                                        doubleTapMode = if (button == null) {
                                            StickDoubleTapMode.PRESS_ONCE
                                        } else {
                                            selectedPlacement.doubleTapMode
                                        }
                                    )
                                )
                            )
                        },
                        tagPrefix = "stick_double_tap_button",
                        contentDescription = "Select double-tap button"
                    )
                }
            }

            if (showDoubleTapMode) {
                item(
                    isFirst = false,
                    isLast = touchZoneTitle == null
                ) {
                    DoubleTapModePicker(
                        selected = selectedPlacement.doubleTapMode,
                        onSelect = { mode ->
                            onUpdatePreset(
                                preset.updatePlacement(
                                    selectedPlacement.copy(doubleTapMode = mode)
                                )
                            )
                        },
                        tagPrefix = "stick_double_tap_mode"
                    )
                }
            }

            if (hasTriggerAimControls) {
                item(
                    isFirst = false,
                    isLast = true,
                    startsNewGroup = separateBehaviorCard &&
                        !selectedControl.supportsToggle &&
                        !showAdsButtonOption,
                    cardLabel = if (separateBehaviorCard &&
                        !selectedControl.supportsToggle &&
                        !showAdsButtonOption
                    ) {
                        "Behavior"
                    } else {
                        null
                    }
                ) {
                    ExpressiveSwitchItem(
                        title = "Aim while pressed",
                        checked = preset.triggerDragAimEnabled,
                        onCheckedChange = { enabled ->
                            onUpdatePreset(preset.copy(triggerDragAimEnabled = enabled))
                        },
                        switchTag = "trigger_drag_aim_switch"
                    )
                }
            }

            if (touchZoneTitle != null && onTouchZoneChange != null) {
                item(isFirst = false, isLast = true) {
                    ExpressiveSwitchItem(
                        title = touchZoneTitle,
                        checked = touchZoneChecked,
                        onCheckedChange = onTouchZoneChange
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
    onUpdatePreset: (ControllerPreset) -> Unit
) {
    val buttonControls = remember {
        ControlType.entries.filter { it != ControlType.LEFT_STICK && it != ControlType.RIGHT_STICK }
    }
    val activeButton = selectedControl.takeIf { it in buttonControls } ?: buttonControls.first()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ControlInspectorPanel(
            preset = preset,
            selectedControl = activeButton,
            selectedPlacement = preset.placementFor(activeButton),
            onUpdatePreset = onUpdatePreset,
            separateBehaviorCard = true
        )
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
        ControlInspectorPanel(
            preset = preset,
            selectedControl = ControlType.LEFT_STICK,
            selectedPlacement = preset.placementFor(ControlType.LEFT_STICK),
            onUpdatePreset = onUpdatePreset,
            singleCard = true,
            touchZoneTitle = "Left Half Move",
            touchZoneChecked = preset.leftMoveZoneEnabled,
            onTouchZoneChange = { enabled ->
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
        ControlInspectorPanel(
            preset = preset,
            selectedControl = ControlType.RIGHT_STICK,
            selectedPlacement = preset.placementFor(ControlType.RIGHT_STICK),
            onUpdatePreset = onUpdatePreset,
            singleCard = true,
            touchZoneTitle = "Right Half Look",
            touchZoneChecked = preset.fpsRightZoneEnabled,
            onTouchZoneChange = { enabled ->
                val updatedControls = preset.controls.map {
                    if (it.type == ControlType.RIGHT_STICK) it.copy(visible = !enabled) else it
                }
                onUpdatePreset(
                    preset.copy(
                        fpsRightZoneEnabled = enabled,
                        controls = updatedControls
                    )
                )
            }
        )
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
    onUpdatePreset: (ControllerPreset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ExpressiveSectionGroupHeader(title = "Canvas")
        CanvasSettingsPanel(
            preset = preset,
            onUpdatePreset = onUpdatePreset
        )
    }
}

@Composable
internal fun SelectedControlOptionsPanel(
    preset: ControllerPreset,
    selectedControl: ControlType,
    antiDeadzone: Float = TouchMouseLookFilter.DEFAULT_ANTI_DEADZONE,
    onUpdateAntiDeadzone: (Float) -> Unit = {},
    onUpdatePreset: (ControllerPreset) -> Unit
) {
    val isStick = selectedControl == ControlType.LEFT_STICK ||
        selectedControl == ControlType.RIGHT_STICK
    val onLeftMoveZoneChange: (Boolean) -> Unit = { enabled ->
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
    val onRightLookZoneChange: (Boolean) -> Unit = { enabled ->
        val updatedControls = preset.controls.map {
            if (it.type == ControlType.RIGHT_STICK) it.copy(visible = !enabled) else it
        }
        onUpdatePreset(
            preset.copy(
                fpsRightZoneEnabled = enabled,
                controls = updatedControls
            )
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ControlInspectorPanel(
            preset = preset,
            selectedControl = selectedControl,
            selectedPlacement = preset.placementFor(selectedControl),
            onUpdatePreset = onUpdatePreset,
            singleCard = isStick,
            separateBehaviorCard = !isStick,
            touchZoneTitle = when (selectedControl) {
                ControlType.LEFT_STICK -> "Left Half Move"
                ControlType.RIGHT_STICK -> "Right Half Look"
                else -> null
            },
            touchZoneChecked = when (selectedControl) {
                ControlType.LEFT_STICK -> preset.leftMoveZoneEnabled
                ControlType.RIGHT_STICK -> preset.fpsRightZoneEnabled
                else -> false
            },
            onTouchZoneChange = when (selectedControl) {
                ControlType.LEFT_STICK -> onLeftMoveZoneChange
                ControlType.RIGHT_STICK -> onRightLookZoneChange
                else -> null
            }
        )
        if (isStick) {
            AimControlPanel(
                preset = preset,
                antiDeadzone = antiDeadzone,
                onUpdateAntiDeadzone = onUpdateAntiDeadzone,
                onUpdatePreset = onUpdatePreset
            )
        }
    }
}

@Composable
private fun SprintButtonDropdown(
    preset: ControllerPreset,
    onUpdatePreset: (ControllerPreset) -> Unit
) {
    ButtonPickerDropdown(
        title = "Sprint",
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
    subtitle: String? = null,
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
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
private fun DoubleTapModePicker(
    selected: StickDoubleTapMode,
    onSelect: (StickDoubleTapMode) -> Unit,
    tagPrefix: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Double-tap action",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        StickDoubleTapMode.selectable.forEach { mode ->
            val isSelected = mode == selected
            Surface(
                onClick = { onSelect(mode) },
                shape = RoundedCornerShape(14.dp),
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
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .testTag("${tagPrefix}_option_${mode.name.lowercase()}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected",
                            modifier = Modifier.size(18.dp)
                        )
                    }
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
    compact: Boolean = false,
    maxIcons: Int = MAX_CONTROL_ICONS
) {
    val options = remember { ControlIcon.alphabeticalOptions() }
    val rowScroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rowScroll)
                .testTag("${tagPrefix}_row"),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val noneSelected = selected.isEmpty()
            Surface(
                onClick = { onSelect(emptyList()) },
                shape = RoundedCornerShape(12.dp),
                color = if (noneSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                contentColor = if (noneSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .heightIn(min = 56.dp)
                    .testTag("${tagPrefix}_option_none")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "None",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            }
            options.forEach { iconOption ->
                val isSelected = iconOption in selected
                Surface(
                    onClick = { onSelect(toggleControlIconSelection(selected, iconOption, maxIcons)) },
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
    onUpdatePreset: (ControllerPreset) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val splitPercent = (GridSnapper.snapTouchSplit(preset.leftTouchSplit) * 100f).roundToInt()
    var lastHapticSplitPercent by remember(preset.id) { mutableIntStateOf(splitPercent) }
    ExpressiveGroupedStack {
        item(isFirst = true, isLast = false) {
            ExpressiveSliderItem(
                icon = Icons.Default.Opacity,
                title = "Opacity",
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Grid",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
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

        item(isFirst = false, isLast = false) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Theme",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ControllerTheme.entries.forEach { option ->
                        val isSelected = preset.theme == option
                        Surface(
                            onClick = { onUpdatePreset(preset.copy(theme = option)) },
                            shape = RoundedCornerShape(50),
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
                                .heightIn(min = 44.dp)
                                .testTag("theme_chip_${option.name.lowercase()}")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = option.label,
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

        item(isFirst = false, isLast = true) {
            ExpressiveSliderItem(
                icon = Icons.Default.SwapHoriz,
                title = "Left/Right split",
                subtitle = "Left $splitPercent% · Right ${100 - splitPercent}%",
                valueText = "$splitPercent%",
                value = GridSnapper.snapTouchSplit(preset.leftTouchSplit),
                valueRange = GridSnapper.MIN_TOUCH_SPLIT..GridSnapper.MAX_TOUCH_SPLIT,
                steps = GridSnapper.TOUCH_SPLIT_STEPS,
                onValueChange = { raw ->
                    val snapped = GridSnapper.snapTouchSplit(raw)
                    val percent = (snapped * 100f).roundToInt()
                    if (percent != lastHapticSplitPercent) {
                        lastHapticSplitPercent = percent
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    if (snapped != preset.leftTouchSplit) {
                        onUpdatePreset(preset.copy(leftTouchSplit = snapped))
                    }
                },
                sliderTag = "left_right_split_slider"
            )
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
                        title = "Sensitivity",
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
                        title = "Deadzone",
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
                        title = "Invert Y",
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
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 6.dp)
    )
}

class ExpressiveStackScope {
    class Entry(
        val isFirst: Boolean,
        val isLast: Boolean,
        val startsNewGroup: Boolean,
        val cardLabel: String?,
        val content: @Composable () -> Unit
    )

    val items = mutableListOf<Entry>()

    fun item(
        isFirst: Boolean,
        isLast: Boolean,
        startsNewGroup: Boolean = false,
        cardLabel: String? = null,
        content: @Composable () -> Unit
    ) {
        items.add(Entry(isFirst, isLast, startsNewGroup, cardLabel, content))
    }
}

@Composable
fun ExpressiveGroupedStack(
    singleCard: Boolean = false,
    content: ExpressiveStackScope.() -> Unit
) {
    val scope = ExpressiveStackScope().apply(content)
    if (singleCard) {
        val groups = mutableListOf<MutableList<ExpressiveStackScope.Entry>>()
        val currentGroup = mutableListOf<ExpressiveStackScope.Entry>()
        scope.items.forEachIndexed { index, entry ->
            if (index > 0 && entry.startsNewGroup && currentGroup.isNotEmpty()) {
                groups.add(currentGroup.toMutableList())
                currentGroup.clear()
            }
            currentGroup.add(entry)
        }
        if (currentGroup.isNotEmpty()) {
            groups.add(currentGroup)
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            groups.forEach { group ->
                val cardLabel = group.firstNotNullOfOrNull { it.cardLabel }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (cardLabel != null) {
                        Text(
                            text = cardLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            group.forEachIndexed { index, entry ->
                                entry.content()
                                if (index < group.lastIndex) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                            .height(1.dp)
                                            .background(
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        scope.items.forEach { entry ->
            val isFirst = entry.isFirst
            val isLast = entry.isLast
            val itemContent = entry.content
            val topCorner = if (isFirst) 24.dp else 8.dp
            val bottomCorner = if (isLast) 24.dp else 8.dp
            Surface(
                shape = RoundedCornerShape(
                    topStart = topCorner,
                    topEnd = topCorner,
                    bottomStart = bottomCorner,
                    bottomEnd = bottomCorner
                ),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                itemContent()
            }
        }
    }
}

@Composable
fun ExpressiveSliderItem(
    icon: ImageVector? = null,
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
                if (icon != null) {
                    LeadingOptionIcon(icon = icon)
                }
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
    icon: ImageVector? = null,
    title: String,
    subtitle: String? = null,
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
            if (icon != null) {
                LeadingOptionIcon(
                    icon = icon,
                    highlighted = checked
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
