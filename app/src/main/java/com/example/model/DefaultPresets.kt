package com.example.model

object DefaultPresets {
    const val ID_FPS_PRO = "preset_fps_pro"
    const val ID_CONSOLE_FULL = "preset_console_full"
    const val ID_PLAYSTATION = "preset_console_playstation"
    const val ID_SWITCH = "preset_console_switch"

    // Controls sit on 4dp grid steps. A 100dp control is 25 steps wide, so columns
    // 2 / 27 / 52 and rows 2 / 27 / 52 dock flush into a 3x3 cluster in each bottom corner.
    private const val COL_0 = 2
    private const val COL_1 = 27
    private const val COL_2 = 52
    private const val COL_3 = 77
    private const val ROW_0 = 2
    private const val ROW_1 = 27
    private const val ROW_2 = 52

    val all: List<ControllerPreset> = listOf(
        fpsPro(),
        consoleFull(),
        playstationGeneric(),
        switchGeneric()
    )

    fun byId(id: String): ControllerPreset? = all.firstOrNull { it.id == id }

    fun fpsPro(): ControllerPreset = ControllerPreset(
        id = ID_FPS_PRO,
        name = "FPS",
        description = "",
        category = PresetCategory.FPS,
        isBuiltIn = true,
        opacity = 0.5f,
        theme = ControllerTheme.XBOX,
        leftMoveZoneEnabled = true,
        fpsRightZoneEnabled = true,
        fpsLookSensitivity = 4.0f,
        triggerDragAimEnabled = true,
        invertRightY = false,
        controls = listOf(
            // Left bottom corner cluster
            ControlPlacement(ControlType.LEFT_STICK, anchorRight = false, xSteps = COL_0, bottomSteps = ROW_0, visible = false, toggleable = false),
            ControlPlacement(ControlType.DPAD, anchorRight = false, xSteps = COL_0, bottomSteps = ROW_0, visible = true, toggleable = false),
            ControlPlacement(ControlType.BUTTON_L3, anchorRight = false, xSteps = COL_1, bottomSteps = ROW_0, visible = true, toggleable = true),
            ControlPlacement(ControlType.BUTTON_LB, anchorRight = false, xSteps = COL_0, bottomSteps = ROW_2, visible = true, toggleable = false),
            ControlPlacement(ControlType.BUTTON_BACK, anchorRight = false, xSteps = COL_1, bottomSteps = ROW_2, visible = true, toggleable = false),
            ControlPlacement(ControlType.BUTTON_START, anchorRight = false, xSteps = COL_2, bottomSteps = ROW_2, visible = true, toggleable = false),

            // Right bottom corner cluster
            ControlPlacement(ControlType.RIGHT_STICK, anchorRight = true, xSteps = COL_0, bottomSteps = ROW_0, visible = false, toggleable = false),
            ControlPlacement(ControlType.TRIGGER_RT, anchorRight = true, xSteps = COL_0, bottomSteps = ROW_0, visible = true, toggleable = false),
            ControlPlacement(ControlType.TRIGGER_LT, anchorRight = true, xSteps = COL_1, bottomSteps = ROW_0, visible = true, toggleable = false),
            ControlPlacement(ControlType.BUTTON_R3, anchorRight = true, xSteps = COL_2, bottomSteps = ROW_0, visible = true, toggleable = false),
            ControlPlacement(ControlType.BUTTON_A, anchorRight = true, xSteps = COL_0, bottomSteps = ROW_1, visible = true, toggleable = false),
            ControlPlacement(ControlType.BUTTON_B, anchorRight = true, xSteps = COL_1, bottomSteps = ROW_1, visible = true, toggleable = false),
            ControlPlacement(ControlType.BUTTON_RB, anchorRight = true, xSteps = COL_2, bottomSteps = ROW_1, visible = true, toggleable = false),
            ControlPlacement(ControlType.BUTTON_X, anchorRight = true, xSteps = COL_0, bottomSteps = ROW_2, visible = true, toggleable = false),
            ControlPlacement(ControlType.BUTTON_Y, anchorRight = true, xSteps = COL_1, bottomSteps = ROW_2, visible = true, toggleable = false),
            ControlPlacement(ControlType.SETTINGS, anchorRight = true, xSteps = COL_2, bottomSteps = ROW_2, visible = true, toggleable = false)
        )
    )

    fun consoleFull(): ControllerPreset = ControllerPreset(
        id = ID_CONSOLE_FULL,
        name = "Xbox",
        description = "",
        category = PresetCategory.CONSOLE,
        isBuiltIn = true,
        opacity = 0.80f,
        theme = ControllerTheme.XBOX,
        fpsRightZoneEnabled = false,
        fpsLookSensitivity = 4.0f,
        triggerDragAimEnabled = true,
        controls = listOf(
            // Left bottom corner cluster
            ControlPlacement(ControlType.LEFT_STICK, anchorRight = false, xSteps = COL_0, bottomSteps = ROW_0, visible = true),
            ControlPlacement(ControlType.BUTTON_L3, anchorRight = false, xSteps = COL_1, bottomSteps = ROW_0, visible = true),
            ControlPlacement(ControlType.DPAD, anchorRight = false, xSteps = COL_0, bottomSteps = ROW_1, visible = true),
            ControlPlacement(ControlType.BUTTON_START, anchorRight = false, xSteps = COL_1, bottomSteps = ROW_1, visible = true),
            ControlPlacement(ControlType.BUTTON_LB, anchorRight = false, xSteps = COL_0, bottomSteps = ROW_2, visible = true),
            ControlPlacement(ControlType.TRIGGER_LT, anchorRight = false, xSteps = COL_1, bottomSteps = ROW_2, visible = true),
            ControlPlacement(ControlType.BUTTON_BACK, anchorRight = false, xSteps = COL_2, bottomSteps = ROW_2, visible = true),

            // Right bottom corner cluster
            ControlPlacement(ControlType.RIGHT_STICK, anchorRight = true, xSteps = COL_0, bottomSteps = ROW_0, visible = true),
            ControlPlacement(ControlType.BUTTON_R3, anchorRight = true, xSteps = COL_1, bottomSteps = ROW_0, visible = true),
            ControlPlacement(ControlType.TRIGGER_RT, anchorRight = true, xSteps = COL_2, bottomSteps = ROW_0, visible = true),
            ControlPlacement(ControlType.BUTTON_A, anchorRight = true, xSteps = COL_0, bottomSteps = ROW_1, visible = true),
            ControlPlacement(ControlType.BUTTON_B, anchorRight = true, xSteps = COL_1, bottomSteps = ROW_1, visible = true),
            ControlPlacement(ControlType.BUTTON_RB, anchorRight = true, xSteps = COL_2, bottomSteps = ROW_1, visible = true),
            ControlPlacement(ControlType.BUTTON_X, anchorRight = true, xSteps = COL_0, bottomSteps = ROW_2, visible = true),
            ControlPlacement(ControlType.BUTTON_Y, anchorRight = true, xSteps = COL_1, bottomSteps = ROW_2, visible = true),
            ControlPlacement(ControlType.SETTINGS, anchorRight = true, xSteps = COL_2, bottomSteps = ROW_2, visible = true)
        )
    )

    fun playstationGeneric(): ControllerPreset = ControllerPreset(
        id = ID_PLAYSTATION,
        name = "PlayStation",
        description = "",
        category = PresetCategory.CONSOLE,
        isBuiltIn = true,
        opacity = 0.80f,
        theme = ControllerTheme.PLAYSTATION,
        fpsRightZoneEnabled = false,
        fpsLookSensitivity = 4.0f,
        triggerDragAimEnabled = true,
        controls = listOf(
            // Left bottom corner cluster
            ControlPlacement(ControlType.LEFT_STICK, anchorRight = false, xSteps = COL_0, bottomSteps = ROW_0, visible = true),
            ControlPlacement(ControlType.BUTTON_L3, anchorRight = false, xSteps = COL_1, bottomSteps = ROW_0, visible = true),
            ControlPlacement(ControlType.DPAD, anchorRight = false, xSteps = COL_0, bottomSteps = ROW_1, visible = true),
            ControlPlacement(ControlType.BUTTON_START, anchorRight = false, xSteps = COL_1, bottomSteps = ROW_1, visible = true),
            ControlPlacement(ControlType.BUTTON_LB, anchorRight = false, xSteps = COL_0, bottomSteps = ROW_2, visible = true),
            ControlPlacement(ControlType.TRIGGER_LT, anchorRight = false, xSteps = COL_1, bottomSteps = ROW_2, visible = true),
            ControlPlacement(ControlType.BUTTON_BACK, anchorRight = false, xSteps = COL_2, bottomSteps = ROW_2, visible = true),

            // Right bottom corner cluster
            ControlPlacement(ControlType.RIGHT_STICK, anchorRight = true, xSteps = COL_0, bottomSteps = ROW_0, visible = true),
            ControlPlacement(ControlType.BUTTON_R3, anchorRight = true, xSteps = COL_1, bottomSteps = ROW_0, visible = true),
            ControlPlacement(ControlType.TRIGGER_RT, anchorRight = true, xSteps = COL_2, bottomSteps = ROW_0, visible = true),
            ControlPlacement(ControlType.BUTTON_X, anchorRight = true, xSteps = COL_0, bottomSteps = ROW_1, visible = true),
            ControlPlacement(ControlType.BUTTON_Y, anchorRight = true, xSteps = COL_1, bottomSteps = ROW_1, visible = true),
            ControlPlacement(ControlType.BUTTON_RB, anchorRight = true, xSteps = COL_2, bottomSteps = ROW_1, visible = true),
            ControlPlacement(ControlType.BUTTON_A, anchorRight = true, xSteps = COL_0, bottomSteps = ROW_2, visible = true),
            ControlPlacement(ControlType.BUTTON_B, anchorRight = true, xSteps = COL_1, bottomSteps = ROW_2, visible = true),
            ControlPlacement(ControlType.SETTINGS, anchorRight = true, xSteps = COL_2, bottomSteps = ROW_2, visible = true)
        )
    )

    fun switchGeneric(): ControllerPreset = ControllerPreset(
        id = ID_SWITCH,
        name = "Switch",
        description = "",
        category = PresetCategory.CONSOLE,
        isBuiltIn = true,
        opacity = 0.80f,
        theme = ControllerTheme.SWITCH,
        fpsRightZoneEnabled = false,
        fpsLookSensitivity = 4.0f,
        triggerDragAimEnabled = true,
        controls = listOf(
            // Left bottom corner cluster
            ControlPlacement(ControlType.LEFT_STICK, anchorRight = false, xSteps = COL_0, bottomSteps = ROW_0, visible = true),
            ControlPlacement(ControlType.BUTTON_L3, anchorRight = false, xSteps = COL_1, bottomSteps = ROW_0, visible = true),
            ControlPlacement(ControlType.DPAD, anchorRight = false, xSteps = COL_0, bottomSteps = ROW_1, visible = true),
            ControlPlacement(ControlType.BUTTON_BACK, anchorRight = false, xSteps = COL_1, bottomSteps = ROW_1, visible = true),
            ControlPlacement(ControlType.BUTTON_LB, anchorRight = false, xSteps = COL_0, bottomSteps = ROW_2, visible = true),
            ControlPlacement(ControlType.TRIGGER_LT, anchorRight = false, xSteps = COL_1, bottomSteps = ROW_2, visible = true),

            // Right bottom corner cluster
            ControlPlacement(ControlType.RIGHT_STICK, anchorRight = true, xSteps = COL_0, bottomSteps = ROW_0, visible = true),
            ControlPlacement(ControlType.BUTTON_R3, anchorRight = true, xSteps = COL_1, bottomSteps = ROW_0, visible = true),
            ControlPlacement(ControlType.TRIGGER_RT, anchorRight = true, xSteps = COL_2, bottomSteps = ROW_0, visible = true),
            ControlPlacement(ControlType.BUTTON_A, anchorRight = true, xSteps = COL_0, bottomSteps = ROW_1, visible = true),
            ControlPlacement(ControlType.BUTTON_B, anchorRight = true, xSteps = COL_1, bottomSteps = ROW_1, visible = true),
            ControlPlacement(ControlType.BUTTON_RB, anchorRight = true, xSteps = COL_2, bottomSteps = ROW_1, visible = true),
            ControlPlacement(ControlType.BUTTON_X, anchorRight = true, xSteps = COL_0, bottomSteps = ROW_2, visible = true),
            ControlPlacement(ControlType.BUTTON_Y, anchorRight = true, xSteps = COL_1, bottomSteps = ROW_2, visible = true),
            ControlPlacement(ControlType.BUTTON_START, anchorRight = true, xSteps = COL_2, bottomSteps = ROW_2, visible = true),
            ControlPlacement(ControlType.SETTINGS, anchorRight = true, xSteps = COL_3, bottomSteps = ROW_0, visible = true)
        )
    )
}
