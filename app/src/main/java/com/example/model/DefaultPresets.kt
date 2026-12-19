package com.example.model

object DefaultPresets {
    const val ID_FPS_PRO = "preset_fps_pro"
    const val ID_CONSOLE_FULL = "preset_console_full"

    val all: List<ControllerPreset> = listOf(
        fpsPro(),
        consoleFull()
    )

    fun byId(id: String): ControllerPreset? = all.firstOrNull { it.id == id }

    fun fpsPro(): ControllerPreset = ControllerPreset(
        id = ID_FPS_PRO,
        name = "FPS",
        description = "",
        category = PresetCategory.FPS,
        isBuiltIn = true,
        opacity = 0.5f,
        gridRows = 40,
        snapToGrid = true,
        leftMoveZoneEnabled = true,
        fpsRightZoneEnabled = true,
        fpsLookSensitivity = 3.0f,
        triggerDragAimEnabled = true,
        invertRightY = false,
        controls = listOf(
            ControlPlacement(ControlType.LEFT_STICK, 0.14f, 0.7f, scale = 1.0f, visible = false, toggleable = false),
            ControlPlacement(ControlType.RIGHT_STICK, 0.84f, 0.75f, scale = 1.0f, visible = false, toggleable = false),
            ControlPlacement(ControlType.DPAD, 0.061797738f, 0.325f, scale = 0.8f, visible = true, toggleable = false),
            ControlPlacement(ControlType.TRIGGER_LT, 0.93820226f, 0.9f, scale = 0.95f, visible = true, shape = ButtonShape.PILL, toggleable = false),
            ControlPlacement(ControlType.TRIGGER_RT, 0.8146068f, 0.82500005f, scale = 1.8f, visible = true, shape = ButtonShape.CIRCLE, toggleable = false),
            ControlPlacement(ControlType.BUTTON_LB, 0.061797738f, 0.099999994f, scale = 0.95f, visible = true, shape = ButtonShape.PILL, toggleable = false),
            ControlPlacement(ControlType.BUTTON_RB, 0.93820226f, 0.099999994f, scale = 0.95f, visible = true, shape = ButtonShape.PILL, toggleable = false),
            ControlPlacement(ControlType.BUTTON_A, 0.93820226f, 0.725f, scale = 0.95f, visible = true, shape = ButtonShape.PILL, toggleable = false),
            ControlPlacement(ControlType.BUTTON_B, 0.93820226f, 0.575f, scale = 0.95f, visible = true, shape = ButtonShape.PILL, toggleable = false),
            ControlPlacement(ControlType.BUTTON_X, 0.93820226f, 0.425f, scale = 0.95f, visible = true, shape = ButtonShape.PILL, toggleable = false),
            ControlPlacement(ControlType.BUTTON_Y, 0.93820226f, 0.27499998f, scale = 0.95f, visible = true, shape = ButtonShape.PILL, toggleable = false),
            ControlPlacement(ControlType.BUTTON_L3, 0.061797738f, 0.9f, scale = 0.95f, visible = true, shape = ButtonShape.PILL, toggleable = true),
            ControlPlacement(ControlType.BUTTON_R3, 0.71348315f, 0.9f, scale = 0.95f, visible = true, shape = ButtonShape.CIRCLE, toggleable = false),
            ControlPlacement(ControlType.BUTTON_BACK, 0.4325843f, 0.9f, scale = 0.65000004f, visible = true, shape = ButtonShape.PILL, toggleable = false),
            ControlPlacement(ControlType.BUTTON_START, 0.5674157f, 0.9f, scale = 0.65000004f, visible = true, shape = ButtonShape.PILL, toggleable = false),
            ControlPlacement(ControlType.SETTINGS, 0.5f, 0.9f, scale = 0.90000004f, visible = true, shape = ButtonShape.CIRCLE, toggleable = false)
        )
    )

    fun consoleFull(): ControllerPreset = ControllerPreset(
        id = ID_CONSOLE_FULL,
        name = "XBOX",
        description = "",
        category = PresetCategory.CONSOLE,
        isBuiltIn = true,
        opacity = 0.80f,
        gridRows = GridSnapper.DEFAULT_GRID_ROWS,
        snapToGrid = true,
        fpsRightZoneEnabled = false,
        fpsLookSensitivity = 5.0f,
        triggerDragAimEnabled = true,
        controls = listOf(
            ControlPlacement(ControlType.LEFT_STICK, 0.14f, 0.50f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.DPAD, 0.28f, 0.75f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.RIGHT_STICK, 0.72f, 0.75f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_A, 0.86f, 0.70f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_B, 0.94f, 0.55f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_X, 0.78f, 0.55f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_Y, 0.86f, 0.40f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_LB, 0.12f, 0.20f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.TRIGGER_LT, 0.24f, 0.15f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_RB, 0.88f, 0.20f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.TRIGGER_RT, 0.76f, 0.15f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_L3, 0.08f, 0.80f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_R3, 0.92f, 0.85f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_BACK, 0.40f, 0.10f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.BUTTON_START, 0.60f, 0.10f, scale = 1.0f, visible = true),
            ControlPlacement(ControlType.SETTINGS, 0.50f, 0.10f, scale = 1.0f, visible = true)
        )
    )
}
