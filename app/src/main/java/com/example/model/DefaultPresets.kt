package com.example.model

/**
 * Standard console profiles laid out on the 8dp grid.
 *
 * The PlayStation profile matches the reference layout: D-pad above the left stick.
 * Xbox and Switch swap the D-pad and left stick positions. The four separate D-pad
 * direction buttons are replaced by one circular swipe [ControlType.DPAD] control.
 */
object DefaultPresets {
    const val ID_XBOX = "preset_xbox"
    const val ID_PLAYSTATION = "preset_playstation"
    const val ID_SWITCH = "preset_switch"

    // Sizes from the reference layout: 56dp buttons, 120dp sticks, 144dp swipe D-pad.
    private const val BUTTON_SCALE = 0.56f
    private const val STICK_SCALE = 1.20f
    private const val DPAD_SCALE = 1.44f

    // Shared top shoulder row and bottom stick-click row.
    private const val OUTER_COLUMN = 3
    private const val INNER_COLUMN = 17
    private const val SHOULDER_ROW = 35
    private const val BOTTOM_ROW = 4

    // Right-hand cluster: stick, face buttons, stick click, and overlay menu.
    private const val RIGHT_STICK_COLUMN = 19
    private const val FACE_LEFT = 17
    private const val FACE_CENTER = 10
    private const val FACE_RIGHT = 3
    private const val FACE_TOP_ROW = 27
    private const val FACE_MIDDLE_ROW = 19
    private const val FACE_BOTTOM_ROW = 11

    // PlayStation left side: D-pad upper-outer, left stick lower-inner.
    private const val PS_DPAD_COLUMN = 4
    private const val PS_DPAD_ROW = 14
    private const val PS_STICK_COLUMN = 18
    private const val PS_STICK_ROW = 4

    // Xbox / Switch left side: left stick upper-outer, D-pad lower-inner.
    private const val XBOX_STICK_COLUMN = 6
    private const val XBOX_STICK_ROW = 15
    private const val XBOX_DPAD_COLUMN = 17
    private const val XBOX_DPAD_ROW = 2

    val all: List<ControllerPreset> = listOf(
        xbox(),
        playstation(),
        switch()
    )

    fun byId(id: String): ControllerPreset? = all.firstOrNull { it.id == id }

    fun xbox(): ControllerPreset = consolePreset(
        id = ID_XBOX,
        name = "Xbox",
        theme = ControllerTheme.XBOX,
        leftControls = xboxLeftControls()
    )

    fun playstation(): ControllerPreset = consolePreset(
        id = ID_PLAYSTATION,
        name = "PlayStation",
        theme = ControllerTheme.PLAYSTATION,
        leftControls = playstationLeftControls()
    )

    fun switch(): ControllerPreset = consolePreset(
        id = ID_SWITCH,
        name = "Switch",
        theme = ControllerTheme.SWITCH,
        leftControls = xboxLeftControls()
    )

    private fun consolePreset(
        id: String,
        name: String,
        theme: ControllerTheme,
        leftControls: List<ControlPlacement>
    ): ControllerPreset = ControllerPreset(
        id = id,
        name = name,
        description = "",
        category = PresetCategory.CONSOLE,
        isBuiltIn = true,
        opacity = 0.80f,
        theme = theme,
        controls = leftControls + sharedRightControls() + menuControls()
    )

    private fun playstationLeftControls(): List<ControlPlacement> = listOf(
        ControlPlacement(
            type = ControlType.DPAD,
            anchorRight = false,
            xSteps = PS_DPAD_COLUMN,
            bottomSteps = PS_DPAD_ROW,
            scale = DPAD_SCALE,
            visible = true
        ),
        ControlPlacement(
            type = ControlType.LEFT_STICK,
            anchorRight = false,
            xSteps = PS_STICK_COLUMN,
            bottomSteps = PS_STICK_ROW,
            scale = STICK_SCALE,
            visible = true
        )
    ) + leftSharedControls()

    private fun xboxLeftControls(): List<ControlPlacement> = listOf(
        ControlPlacement(
            type = ControlType.LEFT_STICK,
            anchorRight = false,
            xSteps = XBOX_STICK_COLUMN,
            bottomSteps = XBOX_STICK_ROW,
            scale = STICK_SCALE,
            visible = true
        ),
        ControlPlacement(
            type = ControlType.DPAD,
            anchorRight = false,
            xSteps = XBOX_DPAD_COLUMN,
            bottomSteps = XBOX_DPAD_ROW,
            scale = DPAD_SCALE,
            visible = true
        )
    ) + leftSharedControls()

    private fun leftSharedControls(): List<ControlPlacement> = listOf(
        ControlPlacement(
            type = ControlType.BUTTON_LB,
            anchorRight = false,
            xSteps = INNER_COLUMN,
            bottomSteps = SHOULDER_ROW,
            scale = BUTTON_SCALE,
            visible = true
        ),
        ControlPlacement(
            type = ControlType.TRIGGER_LT,
            anchorRight = false,
            xSteps = OUTER_COLUMN,
            bottomSteps = SHOULDER_ROW,
            scale = BUTTON_SCALE,
            visible = true
        ),
        ControlPlacement(
            type = ControlType.BUTTON_L3,
            anchorRight = false,
            xSteps = OUTER_COLUMN,
            bottomSteps = BOTTOM_ROW,
            scale = BUTTON_SCALE,
            visible = true
        )
    )

    private fun sharedRightControls(): List<ControlPlacement> = listOf(
        ControlPlacement(
            type = ControlType.RIGHT_STICK,
            anchorRight = true,
            xSteps = RIGHT_STICK_COLUMN,
            bottomSteps = BOTTOM_ROW,
            scale = STICK_SCALE,
            visible = true
        ),
        ControlPlacement(
            type = ControlType.BUTTON_Y,
            anchorRight = true,
            xSteps = FACE_CENTER,
            bottomSteps = FACE_TOP_ROW,
            scale = BUTTON_SCALE,
            visible = true
        ),
        ControlPlacement(
            type = ControlType.BUTTON_X,
            anchorRight = true,
            xSteps = FACE_LEFT,
            bottomSteps = FACE_MIDDLE_ROW,
            scale = BUTTON_SCALE,
            visible = true
        ),
        ControlPlacement(
            type = ControlType.BUTTON_B,
            anchorRight = true,
            xSteps = FACE_RIGHT,
            bottomSteps = FACE_MIDDLE_ROW,
            scale = BUTTON_SCALE,
            visible = true
        ),
        ControlPlacement(
            type = ControlType.BUTTON_A,
            anchorRight = true,
            xSteps = FACE_CENTER,
            bottomSteps = FACE_BOTTOM_ROW,
            scale = BUTTON_SCALE,
            visible = true
        ),
        ControlPlacement(
            type = ControlType.BUTTON_RB,
            anchorRight = true,
            xSteps = INNER_COLUMN,
            bottomSteps = SHOULDER_ROW,
            scale = BUTTON_SCALE,
            visible = true
        ),
        ControlPlacement(
            type = ControlType.TRIGGER_RT,
            anchorRight = true,
            xSteps = OUTER_COLUMN,
            bottomSteps = SHOULDER_ROW,
            scale = BUTTON_SCALE,
            visible = true
        ),
        ControlPlacement(
            type = ControlType.BUTTON_R3,
            anchorRight = true,
            xSteps = OUTER_COLUMN,
            bottomSteps = BOTTOM_ROW,
            scale = BUTTON_SCALE,
            visible = true
        )
    )

    private fun menuControls(): List<ControlPlacement> = listOf(
        ControlPlacement(
            type = ControlType.BUTTON_BACK,
            anchorCenterX = true,
            xSteps = -8,
            bottomSteps = 1,
            scale = BUTTON_SCALE,
            visible = false
        ),
        ControlPlacement(
            type = ControlType.BUTTON_START,
            anchorCenterX = true,
            xSteps = 8,
            bottomSteps = 1,
            scale = BUTTON_SCALE,
            visible = false
        ),
        ControlPlacement(
            type = ControlType.SETTINGS,
            anchorCenterX = true,
            xSteps = 0,
            bottomSteps = 1,
            scale = BUTTON_SCALE,
            visible = true
        )
    )
}
