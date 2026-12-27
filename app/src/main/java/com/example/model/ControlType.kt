package com.example.model

import android.view.KeyEvent

val SPRINT_BUTTON_CONTROLS: List<ControlType> = listOf(
    ControlType.BUTTON_A,
    ControlType.BUTTON_B,
    ControlType.BUTTON_X,
    ControlType.BUTTON_Y,
    ControlType.BUTTON_LB,
    ControlType.BUTTON_RB,
    ControlType.BUTTON_L3,
    ControlType.BUTTON_R3,
    ControlType.BUTTON_BACK,
    ControlType.BUTTON_START
)

val ADS_BINDABLE_CONTROLS: List<ControlType> =
    ControlType.entries.filter { it != ControlType.SETTINGS }

fun adsButtonOptionsFor(control: ControlType): List<ControlType> =
    ADS_BINDABLE_CONTROLS.filter { it != control }

fun isValidAdsBinding(source: ControlType, target: ControlType?): Boolean =
    target != null &&
        source in ADS_BINDABLE_CONTROLS &&
        target in ADS_BINDABLE_CONTROLS &&
        target != source

val STICK_DOUBLE_TAP_BUTTONS: List<ControlType> = listOf(
    ControlType.BUTTON_A,
    ControlType.BUTTON_B,
    ControlType.BUTTON_X,
    ControlType.BUTTON_Y,
    ControlType.BUTTON_LB,
    ControlType.BUTTON_RB,
    ControlType.TRIGGER_LT,
    ControlType.TRIGGER_RT,
    ControlType.BUTTON_L3,
    ControlType.BUTTON_R3,
    ControlType.BUTTON_BACK,
    ControlType.BUTTON_START
)

fun isStickDoubleTapSource(control: ControlType): Boolean =
    control == ControlType.LEFT_STICK || control == ControlType.RIGHT_STICK

fun isValidStickDoubleTapBinding(stick: ControlType, button: ControlType?): Boolean =
    button != null && isStickDoubleTapSource(stick) && button in STICK_DOUBLE_TAP_BUTTONS

enum class StickDoubleTapMode(val label: String) {
    PRESS_ONCE("Single press (each double tap)"),
    HOLD_UNTIL_LIFT("Hold until thumb lifted"),
    HOLD_UNTIL_DOUBLE_TAP("Toggle (double tap on, double tap off)");

    companion object {
        /** Modes offered in the editor. HOLD_UNTIL_LIFT is kept only to read old saved profiles. */
        val selectable: List<StickDoubleTapMode> = listOf(PRESS_ONCE, HOLD_UNTIL_DOUBLE_TAP)

        /** Maps the removed hold-until-lift mode to single press. */
        fun normalized(mode: StickDoubleTapMode): StickDoubleTapMode =
            if (mode == HOLD_UNTIL_LIFT) PRESS_ONCE else mode
    }
}

enum class ButtonShape(val label: String) {
    CIRCLE("Circle"),
    ROUNDED("Rounded"),
    PILL("Pill"),
    SQUARE("Square")
}

/**
 * Fixed, non-remappable XInput gamepad controls + the Settings overlay button.
 * Each gamepad control maps immutably to its canonical XInput / Android input target.
 */
enum class ControlType(
    val displayName: String,
    val shortLabel: String,
    val xinputBinding: String,
    val androidCodeSummary: String,
    val baseWidthDp: Float,
    val baseHeightDp: Float,
    val canHide: Boolean = true,
    val supportsDragAim: Boolean = false,
    val supportsShape: Boolean = true,
    val supportsToggle: Boolean = true,
    val defaultShape: ButtonShape = ButtonShape.CIRCLE,
    val keyCode: Int? = null
) {
    LEFT_STICK(
        displayName = "Left Thumbstick",
        shortLabel = "LS",
        xinputBinding = "XInput sThumbLX / sThumbLY",
        androidCodeSummary = "AXIS_X / AXIS_Y",
        baseWidthDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        baseHeightDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        supportsShape = false,
        supportsToggle = false
    ),
    RIGHT_STICK(
        displayName = "Right Thumbstick",
        shortLabel = "RS",
        xinputBinding = "XInput sThumbRX / sThumbRY",
        androidCodeSummary = "AXIS_Z / AXIS_RZ",
        baseWidthDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        baseHeightDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        supportsShape = false,
        supportsToggle = false
    ),
    DPAD(
        displayName = "D-Pad",
        shortLabel = "D-PAD",
        xinputBinding = "XInput DPAD_UP/DOWN/LEFT/RIGHT",
        androidCodeSummary = "AXIS_HAT_X/Y + DPAD",
        baseWidthDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        baseHeightDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        supportsShape = true,
        supportsToggle = false,
        defaultShape = ButtonShape.CIRCLE
    ),
    BUTTON_A(
        displayName = "A Button",
        shortLabel = "A",
        xinputBinding = "XINPUT_GAMEPAD_A (0x1000)",
        androidCodeSummary = "KEYCODE_BUTTON_A",
        baseWidthDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        baseHeightDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        defaultShape = ButtonShape.CIRCLE,
        keyCode = KeyEvent.KEYCODE_BUTTON_A
    ),
    BUTTON_B(
        displayName = "B Button",
        shortLabel = "B",
        xinputBinding = "XINPUT_GAMEPAD_B (0x2000)",
        androidCodeSummary = "KEYCODE_BUTTON_B",
        baseWidthDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        baseHeightDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        defaultShape = ButtonShape.CIRCLE,
        keyCode = KeyEvent.KEYCODE_BUTTON_B
    ),
    BUTTON_X(
        displayName = "X Button",
        shortLabel = "X",
        xinputBinding = "XINPUT_GAMEPAD_X (0x4000)",
        androidCodeSummary = "KEYCODE_BUTTON_X",
        baseWidthDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        baseHeightDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        defaultShape = ButtonShape.CIRCLE,
        keyCode = KeyEvent.KEYCODE_BUTTON_X
    ),
    BUTTON_Y(
        displayName = "Y Button",
        shortLabel = "Y",
        xinputBinding = "XINPUT_GAMEPAD_Y (0x8000)",
        androidCodeSummary = "KEYCODE_BUTTON_Y",
        baseWidthDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        baseHeightDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        defaultShape = ButtonShape.CIRCLE,
        keyCode = KeyEvent.KEYCODE_BUTTON_Y
    ),
    BUTTON_LB(
        displayName = "Left Bumper",
        shortLabel = "LB",
        xinputBinding = "XINPUT_GAMEPAD_LEFT_SHOULDER (0x0100)",
        androidCodeSummary = "KEYCODE_BUTTON_L1",
        baseWidthDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        baseHeightDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        defaultShape = ButtonShape.CIRCLE,
        keyCode = KeyEvent.KEYCODE_BUTTON_L1
    ),
    BUTTON_RB(
        displayName = "Right Bumper",
        shortLabel = "RB",
        xinputBinding = "XINPUT_GAMEPAD_RIGHT_SHOULDER (0x0200)",
        androidCodeSummary = "KEYCODE_BUTTON_R1",
        baseWidthDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        baseHeightDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        defaultShape = ButtonShape.CIRCLE,
        keyCode = KeyEvent.KEYCODE_BUTTON_R1
    ),
    TRIGGER_LT(
        displayName = "Left Trigger (Hold+Drag Aim)",
        shortLabel = "LT",
        xinputBinding = "XInput bLeftTrigger (0..255)",
        androidCodeSummary = "AXIS_LTRIGGER + L2",
        baseWidthDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        baseHeightDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        supportsDragAim = true,
        defaultShape = ButtonShape.CIRCLE,
        keyCode = KeyEvent.KEYCODE_BUTTON_L2
    ),
    TRIGGER_RT(
        displayName = "Right Trigger (Hold+Drag Aim)",
        shortLabel = "RT",
        xinputBinding = "XInput bRightTrigger (0..255)",
        androidCodeSummary = "AXIS_RTRIGGER + R2",
        baseWidthDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        baseHeightDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        supportsDragAim = true,
        defaultShape = ButtonShape.CIRCLE,
        keyCode = KeyEvent.KEYCODE_BUTTON_R2
    ),
    BUTTON_L3(
        displayName = "Left Stick Click",
        shortLabel = "L",
        xinputBinding = "XINPUT_GAMEPAD_LEFT_THUMB (0x0040)",
        androidCodeSummary = "KEYCODE_BUTTON_THUMBL",
        baseWidthDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        baseHeightDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        defaultShape = ButtonShape.CIRCLE,
        keyCode = KeyEvent.KEYCODE_BUTTON_THUMBL
    ),
    BUTTON_R3(
        displayName = "Right Stick Click",
        shortLabel = "R",
        xinputBinding = "XINPUT_GAMEPAD_RIGHT_THUMB (0x0080)",
        androidCodeSummary = "KEYCODE_BUTTON_THUMBR",
        baseWidthDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        baseHeightDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        defaultShape = ButtonShape.CIRCLE,
        keyCode = KeyEvent.KEYCODE_BUTTON_THUMBR
    ),
    BUTTON_BACK(
        displayName = "Back / View",
        shortLabel = "BACK",
        xinputBinding = "XINPUT_GAMEPAD_BACK (0x0020)",
        androidCodeSummary = "KEYCODE_BUTTON_SELECT",
        baseWidthDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        baseHeightDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        defaultShape = ButtonShape.CIRCLE,
        keyCode = KeyEvent.KEYCODE_BUTTON_SELECT
    ),
    BUTTON_START(
        displayName = "Start / Menu",
        shortLabel = "START",
        xinputBinding = "XINPUT_GAMEPAD_START (0x0010)",
        androidCodeSummary = "KEYCODE_BUTTON_START",
        baseWidthDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        baseHeightDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        defaultShape = ButtonShape.CIRCLE,
        keyCode = KeyEvent.KEYCODE_BUTTON_START
    ),
    SETTINGS(
        displayName = "Overlay Settings",
        shortLabel = "CFG",
        xinputBinding = "Opens Preset & Layout HUD",
        androidCodeSummary = "OverPad Menu",
        baseWidthDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        baseHeightDp = GridSnapper.DEFAULT_CONTROL_SIZE_DP,
        canHide = false,
        supportsShape = true,
        supportsToggle = false,
        defaultShape = ButtonShape.CIRCLE
    );

    fun sizeDpFor(shape: ButtonShape): Pair<Float, Float> {
        val side = GridSnapper.DEFAULT_CONTROL_SIZE_DP
        if (!supportsShape) return side to side
        return when (shape) {
            ButtonShape.CIRCLE, ButtonShape.ROUNDED, ButtonShape.SQUARE -> side to side
            ButtonShape.PILL -> GridSnapper.snapDpToGrid(side * GridSnapper.PILL_WIDTH_FACTOR) to side
        }
    }
}
